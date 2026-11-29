package io.github.xingluo.thaumaturgeaspecttooltip.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.xingluo.thaumaturgeaspecttooltip.ThaumaturgeAspectTooltip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/**
 * 文本要素行的可见性开关。按一次键位切换一次，状态<b>按存档分别记忆</b>。
 *
 * <p>口径：<b>首次进入某个存档时显示</b>；在该存档里按过键之后，重进这个存档保持上次的选择。
 * 存储与存档键的算法见 {@link AspectTooltipStateStore}。不是「每次进存档都回到显示」，
 * 也不是全局一个开关——两个存档可以一个显示、一个隐藏。
 *
 * <p>只管本模组追加的那几行：本体原生的文本要素行（源质容器、{@code ILabel} 物品）与
 * Shift 图形 Chip 一律不受影响，仍然归本体显示。
 *
 * <p><b>为什么用 InputEvent 而不是 {@code KeyMapping#consumeClick()} 轮询：</b>
 * vanilla 的 {@code KeyboardHandler#keyPress} 只在 {@code minecraft.screen == null} 时
 * 才把按键派发给 {@code KeyMapping.click()}，而 tooltip 只在打开界面时才会渲染——
 * 也就是玩家真正需要按键的那一刻（背包里悬停物品），轮询永远收不到点击。
 * {@link InputEvent.Key} 与 {@link InputEvent.MouseButton.Pre} 不依赖这个前提，界面开着也照常到达：
 * 前者在屏幕处理之后、只要界面没消费掉该键就触发，后者在屏幕处理之前。
 */
@EventBusSubscriber(modid = ThaumaturgeAspectTooltip.MOD_ID, value = Dist.CLIENT)
public final class AspectTooltipVisibility {
    /** 进存档前、以及没有记录的存档的值：显示。 */
    private static final boolean DEFAULT_VISIBLE = true;

    private static boolean visible = DEFAULT_VISIBLE;

    /** 当前存档的存储键；不在世界里时为 {@code null}。 */
    private static String worldKey;

    private AspectTooltipVisibility() {}

    /** 文本要素行是否应当显示。{@link AspectTooltipHandler} 每次写 tooltip 前都问一次。 */
    public static boolean isVisible() {
        return visible;
    }

    /** 进存档：按存档键取出上次的状态，没记录就是默认显示。 */
    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        worldKey = AspectTooltipStateStore.currentWorldKey();
        visible = AspectTooltipStateStore.read(worldKey, DEFAULT_VISIBLE);
    }

    /** 退存档：清掉存档键，避免把下一个存档的切换写到上一个存档名下。 */
    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        worldKey = null;
        visible = DEFAULT_VISIBLE;
    }

    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        // GLFW_REPEAT（长按）不算，一次按下只切一次。
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        if (isToggleKey(InputConstants.getKey(event.getKey(), event.getScanCode()))) {
            toggle();
        }
    }

    @SubscribeEvent
    public static void onMouseInput(InputEvent.MouseButton.Pre event) {
        if (event.getAction() != GLFW.GLFW_PRESS) {
            return;
        }
        // 键位可以被绑到鼠标键；界面开着时 vanilla 不会把这些点击派给 KeyMapping，只能自己收。
        if (isToggleKey(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            toggle();
        }
    }

    /** {@code isActiveAndMatches} 同时校验按键、键位修饰键与冲突上下文，比自己比对 keyCode 稳。 */
    private static boolean isToggleKey(InputConstants.Key key) {
        return AspectTooltipKeyMappings.TOGGLE_ASPECT_TEXT.isActiveAndMatches(key);
    }

    private static void toggle() {
        // 在搜索框一类的输入框里打字时不响应，免得按到绑定的字母就翻状态。
        // 判定条件与 vanilla 派发键位时的 EditBox 检查一致。
        if (isTypingInTextField()) {
            return;
        }
        // 兜底：万一进档事件没按预期到达，用当前世界现算一次键，仍然按存档记。
        if (worldKey == null) {
            worldKey = AspectTooltipStateStore.currentWorldKey();
        }
        visible = !visible;
        AspectTooltipStateStore.write(worldKey, visible);
    }

    private static boolean isTypingInTextField() {
        Screen screen = Minecraft.getInstance().screen;
        return screen != null
                && screen.getFocused() instanceof EditBox editBox
                && editBox.canConsumeInput();
    }
}
