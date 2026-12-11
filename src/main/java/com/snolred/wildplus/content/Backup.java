package com.snolred.wildplus.content;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 5.3.9 자동 백업: 세계 폴더를 통째로 zip 으로 (게임 폴더/wildplus_backups/세계이름/).
 * · 세계를 켤 때 (모드 없이 연 적이 있어도 그 전 상태가 남도록, 켜자마자 저장 전 상태)
 * · 켜져 있는 동안 1시간마다 (저장한 뒤)
 * · 세계를 끌 때 (저장이 끝난 뒤)
 * 세계마다 최근 12개만 보관 · /backup (관리자) 으로 바로 만들기.
 */
public final class Backup {
    private Backup() {}

    private static final int KEEP = 12;
    private static final long EVERY = 20L * 60 * 60;
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private static Path worldDir(MinecraftServer s) {
        return s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
    }

    private static Path backupDir(Path world) throws IOException {
        Path d = FMLPaths.GAMEDIR.get().resolve("wildplus_backups").resolve(world.getFileName().toString());
        Files.createDirectories(d);
        return d;
    }

    /** 세계 폴더를 zip 으로 · 돌려주는 값 = 크기(바이트), 실패하면 -1 */
    static long zip(Path world, String why) {
        try {
            Path dir = backupDir(world);
            Path out = dir.resolve(world.getFileName() + "_" + LocalDateTime.now().format(FMT) + "_" + why + ".zip");
            Path tmp = dir.resolve(out.getFileName() + ".part");
            List<Path> files = new ArrayList<>();
            try (var st = Files.walk(world)) {
                st.filter(Files::isRegularFile).filter(f -> !f.getFileName().toString().equals("session.lock")).forEach(files::add);
            }
            try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(tmp))) {
                z.setLevel(Deflater.BEST_SPEED); // 지역 파일은 이미 압축돼 있어서 빠르게
                for (Path f : files) {
                    try {
                        byte[] b = Files.readAllBytes(f);
                        z.putNextEntry(new ZipEntry(world.getFileName() + "/" + world.relativize(f).toString().replace('\\', '/')));
                        z.write(b);
                        z.closeEntry();
                    } catch (IOException ignored) { // 쓰는 중인 파일은 건너뜀
                    }
                }
            }
            Files.move(tmp, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            prune(dir);
            return Files.size(out);
        } catch (Exception e) {
            com.snolred.wildplus.WildPlus.LOGGER.warn("[wildplus] 백업 실패", e);
            return -1;
        }
    }

    private static void prune(Path dir) throws IOException {
        List<Path> zips = new ArrayList<>();
        try (var st = Files.list(dir)) {
            st.filter(f -> f.getFileName().toString().endsWith(".zip")).forEach(zips::add);
        }
        zips.sort(Comparator.comparing(f -> f.getFileName().toString()));
        for (int i = 0; i < zips.size() - KEEP; i++) Files.deleteIfExists(zips.get(i));
    }

    private static void say(MinecraftServer s, String msg, ChatFormatting c) {
        s.getPlayerList().broadcastSystemMessage(Component.literal(msg).withStyle(c), false);
    }

    /** 다른 일꾼 스레드에서 zip (게임이 멈추지 않게) */
    private static void async(MinecraftServer s, String why, boolean announce) {
        if (!RUNNING.compareAndSet(false, true)) return;
        Path world = worldDir(s);
        Thread t = new Thread(() -> {
            try {
                long size = zip(world, why);
                if (announce) s.execute(() -> say(s, size >= 0 ? String.format("💾 자동 백업 완료 (%.1f MB · wildplus_backups 폴더)", size / 1048576.0)
                        : "💾 백업에 실패했어요 · 로그를 확인해 주세요", size >= 0 ? ChatFormatting.DARK_GREEN : ChatFormatting.RED));
            } finally {
                RUNNING.set(false);
            }
        }, "wildplus-backup");
        t.setDaemon(false);
        t.start();
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        async(e.getServer(), "start", false);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MinecraftServer s = e.getServer();
        if (s.getTickCount() > 0 && s.getTickCount() % EVERY == 0 && !s.getPlayerList().getPlayers().isEmpty()) {
            s.saveEverything(true, true, false);
            async(s, "hourly", true);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        // 끌 때는 저장이 다 끝난 뒤라 가장 깨끗함 · 게임이 닫히기 전에 끝나도록 바로 실행
        for (int i = 0; i < 200 && RUNNING.get(); i++) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException ignored) {
            }
        }
        zip(worldDir(e.getServer()), "stop");
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(net.minecraft.commands.Commands.literal("backup")
                .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> {
                    MinecraftServer s = ctx.getSource().getServer();
                    s.saveEverything(true, true, false);
                    say(s, "💾 백업을 만들고 있어요…", ChatFormatting.GRAY);
                    async(s, "manual", true);
                    return 1;
                }));
    }
}
