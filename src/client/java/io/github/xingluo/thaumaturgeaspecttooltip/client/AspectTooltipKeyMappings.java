package io.github.xingluo.thaumaturgeaspecttooltip.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.xingluo.thaumaturgeaspecttooltip.ThaumaturgeAspectTooltip;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/**
 * 本模组唯一的键位：切换文本要素行的显示与隐藏。
 *
 * <p>只在「控制」设置里注册一个键位，默认<b>不绑定按键</b>（{@link InputConstants#UNKNOWN}，
 * 界面显示为「未绑定」/「Not bound」），玩家自己决定绑什么。
 *
 * <p>文案三处都走翻译键，译文见 {@code assets/thaumaturge_aspect_tooltip/lang/}：
 * 分类 {@link #CATEGORY_KEY}、键位名 {@link #TOGGLE_KEY}。
 *
 * <p>注册走 MOD 总线的 {@link RegisterKeyMappingsEvent}，所以本类的
 * {@code @EventBusSubscriber} 必须显式写 {@code bus = Bus.MOD}；按键输入的处理在
 * {@link AspectTooltipVisibility}（GAME 总线），两者刻意分开——一个类只能挂一条总线。
 *
 * <p>{@code Bus} 在 NeoForge 21.1 已标 {@code forRemoval}：官方口径是把 MOD 总线监听改成在
 * {@code @Mod} 构造器里 {@code modBus.addListener(...)}。本仓库做不到——{@code @Mod} 入口在
 * {@code src/main}，而 main 的编译期类路径不含 client 源集输出，引用不了本类。
 * 故先在受支持的 21.1.x 线内继续用注解并抑制告警；将来若入口整体迁到 client 源集再改。
 */
@SuppressWarnings("removal")
@EventBusSubscriber(modid = ThaumaturgeAspectTooltip.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class AspectTooltipKeyMappings {
    /** 「控制」界面里的分类名，用本模组的分类，不蹭本体。 */
    public static final String CATEGORY_KEY = "key.categories.thaumaturge_aspect_tooltip";

    /** 键位名。 */
    public static final String TOGGLE_KEY = "key.thaumaturge_aspect_tooltip.toggle_aspect_text";

    /**
     * 默认值 {@link InputConstants#UNKNOWN}（-1）：不绑定任何键与鼠标键。
     * 玩家在控制设置里改过之后，NeoForge 会把新值写进 {@code options.txt}。
     */
    public static final KeyMapping TOGGLE_ASPECT_TEXT = new KeyMapping(
            TOGGLE_KEY,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            CATEGORY_KEY);

    private AspectTooltipKeyMappings() {}

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_ASPECT_TEXT);
    }
}
