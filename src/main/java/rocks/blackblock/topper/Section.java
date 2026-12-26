package rocks.blackblock.topper;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import rocks.blackblock.basalt.gui.texture.GuiIcons;
import rocks.blackblock.basalt.gui.texture.IconTexture;

/** The sections of the creative screen, by the names the catalogues know them by and in the order of their tabs. */
enum Section implements StringRepresentable {
    BUILDING_BLOCKS("building_blocks", "Building Blocks", GuiIcons.CUBE),
    FUNCTIONAL_BLOCKS("functional_blocks", "Functional Blocks", GuiIcons.CUBE_SPECIAL),
    COSMETICS("cosmetics", "Cosmetics", GuiIcons.TOPHAT),
    MOB_HEADS("mob_heads", "Mob Heads", GuiIcons.VILLAGER),
    FOOD("food", "Food", GuiIcons.DRUMSTICK),
    MINIGAME_ITEMS("minigame_items", "Minigame/Event Items", GuiIcons.MINI_FLAG),
    OTHER_ITEMS("other_items", "Other Items", GuiIcons.INGOT);

    static final Codec<Section> CODEC = StringRepresentable.fromEnum(Section::values);

    final String title;
    final IconTexture icon;
    private final String key;

    Section(String key, String title, IconTexture icon) {
        this.key = key;
        this.title = title;
        this.icon = icon;
    }

    @Override
    public String getSerializedName() {
        return key;
    }
}
