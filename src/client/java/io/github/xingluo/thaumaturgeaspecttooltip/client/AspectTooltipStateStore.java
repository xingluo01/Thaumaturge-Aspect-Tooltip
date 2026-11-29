package io.github.xingluo.thaumaturgeaspecttooltip.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/**
 * 文本要素行开关的落盘存储：<b>按存档分别记录</b>。
 *
 * <p>口径是「首次进入某个存档时显示」，所以状态不能是全局一个布尔：
 * 每个存档/服务器各记一条，没记录过的存档按默认显示处理。
 *
 * <p>存储位置 {@code config/thaumaturge_aspect_tooltip/visibility.json}，内容是扁平的
 * {@code {存档键: 是否显示}}：
 *
 * <ul>
 *   <li>单机：{@code sp:<存档文件夹名>}，取自集成服务器 {@code LevelResource.ROOT} 的目录名，
 *       改名存档会换键、回到默认显示。</li>
 *   <li>多人：{@code mp:<服务器地址>}，含端口。LAN 直连每次端口可能不同，会视为新存档——
 *       这是刻意取舍，宁可偶尔回默认，也不要把两个服务器混成一条。</li>
 * </ul>
 *
 * <p>纯客户端，不进存档目录、不需要服务端装本模组。读写只在「进存档」与「按键切换」两个时机发生，
 * 文件不存在或读坏了一律按默认显示处理，不抛到渲染路径上。
 */
final class AspectTooltipStateStore {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final Path FILE =
            FMLPaths.CONFIGDIR.get().resolve("thaumaturge_aspect_tooltip").resolve("visibility.json");
    private static final Type MAP_TYPE = new TypeToken<LinkedHashMap<String, Boolean>>() {}.getType();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private AspectTooltipStateStore() {}

    /**
     * 当前所在存档的键；不在世界里（标题界面、连接中）返回 {@code null}。
     * 单机优先——LAN 房主的客户端同时有集成服务器与 {@code currentServer}，要归到单机那个存档上。
     */
    static String currentWorldKey() {
        Minecraft client = Minecraft.getInstance();

        IntegratedServer integrated = client.getSingleplayerServer();
        if (integrated != null) {
            Path folder = integrated.getWorldPath(LevelResource.ROOT).getFileName();
            return folder == null ? null : "sp:" + folder;
        }

        ServerData server = client.getCurrentServer();
        if (server != null && server.ip != null && !server.ip.isBlank()) {
            return "mp:" + server.ip.toLowerCase(Locale.ROOT);
        }
        return null;
    }

    /** 读某个存档的上次状态；没有记录时返回 {@code fallback}（即「首次进入显示」）。 */
    static boolean read(String worldKey, boolean fallback) {
        if (worldKey == null) {
            return fallback;
        }
        return readAll().getOrDefault(worldKey, fallback);
    }

    /** 记下某个存档的状态并立刻落盘；写失败只记日志，不影响本次游戏内的表现。 */
    static void write(String worldKey, boolean visible) {
        if (worldKey == null) {
            return;
        }
        Map<String, Boolean> states = readAll();
        Boolean previous = states.put(worldKey, visible);
        if (previous != null && previous == visible) {
            return;
        }
        try {
            Files.createDirectories(FILE.getParent());
            try (Writer writer = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
                GSON.toJson(states, MAP_TYPE, writer);
            }
        } catch (IOException writeFailed) {
            LOGGER.warn("写入文本要素开关状态失败：{}", FILE, writeFailed);
        }
    }

    private static Map<String, Boolean> readAll() {
        if (!Files.isRegularFile(FILE)) {
            return new LinkedHashMap<>();
        }
        try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            Map<String, Boolean> states = GSON.fromJson(reader, MAP_TYPE);
            return states == null ? new LinkedHashMap<>() : new LinkedHashMap<>(states);
        } catch (IOException | JsonParseException | IllegalStateException readFailed) {
            // 文件坏了不该让玩家进不去世界：当作没有任何记录，全部回默认显示。
            // IllegalStateException 也要接：JSON 形状不对（数组、布尔位写了数字）时 Gson 抛的是它。
            LOGGER.warn("读文本要素开关状态失败，按默认显示处理：{}", FILE, readFailed);
            return new LinkedHashMap<>();
        }
    }
}
