package io.github.xingluo.thaumaturgeaspecttooltip.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.xingluo.thaumaturgeaspecttooltip.ThaumaturgeAspectTooltip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/**
 * 文本要素行的可见性开关。默认可见，按一次键位切换一次。
 *
 * <p>只管本模组追加的那几行：本体原生的文本要素行（源质容器、{@code ILabel} 物品）与
 * Shift 图形 Chip 一律不受影响，仍然归本体显示。
 *
 * <p><b>为什么用 InputEvent 而不是 {@code KeyMapping#consumeClick()} 轮询：</b>
 * vanilla 的 {@code KeyboardHandler#keyPress} 只在 {@code minecraft.screen == null} 时
 * 才把按键派发给 {@code KeyMapping.click()}，而 tooltip 只在打开界面时才会渲染——
 * 也就是玩家真正需要按键的那一刻（背包里悬停物品），轮询永远收不到点击。
 * {@link InputEvent.Key} 与 {@link InputEvent.MouseButton.Pre} 不依赖这个前提，界面开着也照常到达：
 * 前者在屏幕处理之后、只要界面没消费掉该键就触发，后者在屏幕处理之前触发。
 *
 * <p>状态是本进程内的静态布尔，不落盘：重进游戏回到默认的「显示」。
 */
@EventBusSubscriber(modid = ThaumaturgeAspectTooltip.MOD_ID, value = Dist.CLIENT)
public final class AspectTooltipVisibility {
    private static boolean visible = true;

    private AspectTooltipVisibility() {}

    /** 文本要素行是否应当显示。{@link AspectTooltipHandler} 每次写 tooltip 前都问一次。 */
    public static boolean isVisible() {
        return visible;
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
        visible = !visible;
    }

    private static boolean isTypingInTextField() {
        Screen screen = Minecraft.getInstance().screen;
        return screen != null
                && screen.getFocused() instanceof EditBox editBox
                && editBox.canConsumeInput();
    }
}
