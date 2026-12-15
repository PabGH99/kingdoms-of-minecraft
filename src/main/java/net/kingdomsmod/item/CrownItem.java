package net.kingdomsmod.item;

import java.util.function.Consumer;

import net.kingdomsmod.ModContent;
import net.kingdomsmod.realm.Government;
import net.kingdomsmod.realm.Realm;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.jspecify.annotations.Nullable;

/** Royal authority as an object: whoever wears the true crown of a realm rules it (GDD 5.1). */
public class CrownItem extends Item {
	public CrownItem(Properties properties) {
		super(properties);
	}

	public static ItemStack of(Realm realm) {
		ItemStack stack = new ItemStack(ModContent.CROWN);
		stack.set(ModContent.CROWN_DATA, new CrownData(realm.id, realm.crownSerial, realm.name));
		return stack;
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		CrownData data = stack.get(ModContent.CROWN_DATA);

		if (data != null && slot == EquipmentSlot.HEAD && owner.tickCount % 10 == 0 && owner instanceof ServerPlayer player && !player.isSpectator()) {
			Government.wearCrown(player, data);
		}
	}

	@Override
	public Component getName(ItemStack stack) {
		CrownData data = stack.get(ModContent.CROWN_DATA);
		return data == null ? super.getName(stack) : Component.translatable("item.kingdoms.crown.of", data.realmName());
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
		boolean bound = stack.has(ModContent.CROWN_DATA);
		builder.accept(Component.translatable(bound ? "item.kingdoms.crown.bound" : "item.kingdoms.crown.unbound").withStyle(ChatFormatting.GRAY));
	}
}
