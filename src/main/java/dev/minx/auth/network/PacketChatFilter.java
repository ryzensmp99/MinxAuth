package dev.minx.auth.network;

import dev.minx.auth.MinxAuthPlugin;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class PacketChatFilter {

    private static final String HANDLER_NAME = "minxauth_chat_filter";
    private static final long ALLOWED_TTL_MS = 3000L;
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final MinxAuthPlugin plugin;
    private final Map<UUID, Queue<AllowedMessage>> allowedMessages = new ConcurrentHashMap<>();
    private final Map<UUID, Channel> attachedChannels = new ConcurrentHashMap<>();
    private boolean warnedOnce = false;

    public PacketChatFilter(MinxAuthPlugin plugin) {
        this.plugin = plugin;
    }

    public void attach(Player player, Predicate<UUID> isAuthenticatedCheck) {
        UUID uuid = player.getUniqueId();
        Channel channel = resolveChannel(player);
        if (channel == null) {
            return;
        }

        detach(uuid);
        attachedChannels.put(uuid, channel);

        ChannelDuplexHandler handler = new ChannelDuplexHandler() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                if (msg != null && !isAuthenticatedCheck.test(uuid) && shouldFilterPacket(uuid, msg)) {
                    promise.trySuccess();
                    return;
                }
                super.write(ctx, msg, promise);
            }
        };

        Runnable task = () -> {
            try {
                ChannelPipeline pipeline = channel.pipeline();
                if (pipeline.get(HANDLER_NAME) != null) {
                    pipeline.remove(HANDLER_NAME);
                }
                if (pipeline.get("packet_handler") != null) {
                    pipeline.addBefore("packet_handler", HANDLER_NAME, handler);
                } else {
                    pipeline.addLast(HANDLER_NAME, handler);
                }
            } catch (NoSuchElementException | IllegalArgumentException ignored) {
                // Channel closed or handler modified concurrently.
            }
        };

        if (channel.eventLoop().inEventLoop()) {
            task.run();
        } else {
            channel.eventLoop().execute(task);
        }
    }

    public void detach(UUID uuid) {
        allowedMessages.remove(uuid);
        Channel channel = attachedChannels.remove(uuid);
        if (channel == null) {
            return;
        }
        Runnable task = () -> {
            try {
                ChannelPipeline pipeline = channel.pipeline();
                if (pipeline.get(HANDLER_NAME) != null) {
                    pipeline.remove(HANDLER_NAME);
                }
            } catch (NoSuchElementException ignored) {
                // Already removed.
            }
        };
        if (channel.eventLoop().inEventLoop()) {
            task.run();
        } else if (channel.isOpen()) {
            channel.eventLoop().execute(task);
        }
    }

    public void detachAll() {
        for (UUID uuid : new ConcurrentHashMap<>(attachedChannels).keySet()) {
            detach(uuid);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            detach(player.getUniqueId());
        }
        allowedMessages.clear();
    }

    public void allowOutgoingComponent(UUID uuid, Component component) {
        String normalized = normalize(PLAIN.serialize(component));
        Queue<AllowedMessage> queue = allowedMessages.computeIfAbsent(uuid, k -> new ConcurrentLinkedQueue<>());
        pruneExpired(queue);
        queue.add(new AllowedMessage(normalized, System.currentTimeMillis() + ALLOWED_TTL_MS));
    }

    private boolean shouldFilterPacket(UUID uuid, Object packet) {
        String name = packet.getClass().getSimpleName();

        if (name.equals("ClientboundPlayerChatPacket")
                || name.equals("ClientboundDisguisedChatPacket")
                || name.equals("ClientboundSetActionBarTextPacket")
                || name.equals("PlayerChatPacket")
                || name.equals("DisguisedChatPacket")) {
            return true;
        }

        if (name.equals("ClientboundSystemChatPacket") || name.equals("SystemChatPacket")) {
            String text = extractPlainText(packet);
            if (text == null) {
                return true;
            }
            return !consumeAllowed(uuid, normalize(text));
        }

        return false;
    }

    private boolean consumeAllowed(UUID uuid, String normalizedText) {
        Queue<AllowedMessage> queue = allowedMessages.get(uuid);
        if (queue == null) {
            return false;
        }
        pruneExpired(queue);
        Iterator<AllowedMessage> iterator = queue.iterator();
        while (iterator.hasNext()) {
            AllowedMessage allowed = iterator.next();
            if (allowed.text.equals(normalizedText)) {
                iterator.remove();
                return true;
            }
        }
        return false;
    }

    private void pruneExpired(Queue<AllowedMessage> queue) {
        long now = System.currentTimeMillis();
        queue.removeIf(entry -> entry.expiresAt < now);
    }

    private String normalize(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("\r", "").trim();
    }

    private String extractPlainText(Object packet) {
        try {
            for (Method method : packet.getClass().getMethods()) {
                if (method.getParameterCount() == 0
                        && method.getReturnType().getName().endsWith("Component")) {
                    Object comp = method.invoke(packet);
                    if (comp != null) {
                        return invokeGetString(comp);
                    }
                }
            }
            for (Field field : packet.getClass().getDeclaredFields()) {
                if (field.getType().getName().endsWith("Component")) {
                    field.setAccessible(true);
                    Object comp = field.get(packet);
                    if (comp != null) {
                        return invokeGetString(comp);
                    }
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
        return null;
    }

    private String invokeGetString(Object nmsComponent) {
        try {
            Method getString = nmsComponent.getClass().getMethod("getString");
            Object result = getString.invoke(nmsComponent);
            return result instanceof String s ? s : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Channel resolveChannel(Player player) {
        try {
            Method getHandle = player.getClass().getMethod("getHandle");
            Object serverPlayer = getHandle.invoke(player);
            if (serverPlayer == null) {
                return null;
            }
            Object listener = findFieldByTypeSuffix(serverPlayer, "PacketListenerImpl", "PlayerConnection");
            if (listener == null) {
                listener = findFieldByName(serverPlayer, "connection");
            }
            if (listener == null) {
                return null;
            }
            Object networkManager = findFieldByTypeSuffix(listener, ".Connection", ".NetworkManager");
            if (networkManager == null) {
                return null;
            }
            return findChannelField(networkManager);
        } catch (Throwable ex) {
            if (!warnedOnce) {
                warnedOnce = true;
                plugin.getLogger().warning("Packet-level system chat filter unavailable on this server build (" + ex.getMessage() + "). Falling back to Bukkit event chat suppression.");
            }
            return null;
        }
    }

    private Object findFieldByTypeSuffix(Object target, String... suffixes) throws IllegalAccessException {
        Class<?> current = target.getClass();
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                String typeName = field.getType().getName();
                for (String suffix : suffixes) {
                    if (typeName.endsWith(suffix)) {
                        field.setAccessible(true);
                        Object value = field.get(target);
                        if (value != null) {
                            return value;
                        }
                    }
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private Object findFieldByName(Object target, String name) throws IllegalAccessException {
        Class<?> current = target.getClass();
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field.get(target);
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private Channel findChannelField(Object target) throws IllegalAccessException {
        Class<?> current = target.getClass();
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (Channel.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    Object value = field.get(target);
                    if (value instanceof Channel channel) {
                        return channel;
                    }
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private record AllowedMessage(String text, long expiresAt) {
    }
}
