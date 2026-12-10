package com.tom.storagemod;

import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;

import com.tom.storagemod.block.entity.PaintedBlockEntity;
import com.tom.storagemod.client.ClientUtil;
import com.tom.storagemod.client.UnbakedPaintedModel;
import com.tom.storagemod.network.DataPacket;
import com.tom.storagemod.network.NetworkHandler;
import com.tom.storagemod.platform.GameObject;
import com.tom.storagemod.screen.CraftingTerminalScreen;
import com.tom.storagemod.screen.FilingCabinetScreen;
import com.tom.storagemod.screen.InventoryConfiguratorScreen;
import com.tom.storagemod.screen.InventoryLinkScreen;
import com.tom.storagemod.screen.ItemFilterScreen;
import com.tom.storagemod.screen.LevelEmitterScreen;
import com.tom.storagemod.screen.StorageTerminalScreen;
import com.tom.storagemod.screen.TagItemFilterScreen;
import com.tom.storagemod.util.IDataReceiver;

import io.netty.buffer.ByteBufInputStream;

public class StorageModClient implements ClientModInitializer {
	public static KeyMapping openTerm;

	@Override
	public void onInitializeClient() {
		var reg = (WritableRegistry<MenuScreens.ScreenConstructor<?,?>>) BuiltInClientRegistries.MENU_SCREEN;
		MenuScreens.register(reg, Content.storageTerminalMenu.get(), StorageTerminalScreen::new);
		MenuScreens.register(reg, Content.craftingTerminalMenu.get(), CraftingTerminalScreen::new);
		MenuScreens.register(reg, Content.invConfigMenu.get(), InventoryConfiguratorScreen::new);
		MenuScreens.register(reg, Content.levelEmitterMenu.get(), LevelEmitterScreen::new);
		MenuScreens.register(reg, Content.inventoryLink.get(), InventoryLinkScreen::new);
		MenuScreens.register(reg, Content.itemFilterMenu.get(), ItemFilterScreen::new);
		MenuScreens.register(reg, Content.tagItemFilterMenu.get(), TagItemFilterScreen::new);
		MenuScreens.register(reg, Content.filingCabinetMenu.get(), FilingCabinetScreen::new);

		ClientPlayNetworking.registerGlobalReceiver(DataPacket.ID, (p, c) -> {
			if(Minecraft.getInstance().gui.screen() instanceof IDataReceiver d) {
				d.receive(TagValueInput.create(ProblemReporter.DISCARDING, c.player().registryAccess(), p.tag()));
			}
		});

		ModelLoadingPlugin.register(new ModelLoadingPlugin() {
			private Set<BlockState> states = new HashSet<>();

			@Override
			public void initialize(Context ctx) {
				bakeModels(states);
				ctx.modifyBlockModelOnLoad().register((p, c) -> {
					if (states.contains(c.state()) && !(p instanceof UnbakedPaintedModel)) {
						return new UnbakedPaintedModel(p);
					}
					return p;
				});
			}
		});

		BlockColorRegistry.register((state, level, pos, tintValues) -> {
			BlockEntity tile = level.getBlockEntity(pos);
			if(!(tile instanceof PaintedBlockEntity be))return;

			BlockState blockstate = be.getPaintedBlockState();
			if (blockstate == null || blockstate == Blocks.AIR.defaultBlockState()) {
				return;
			}
			List<BlockTintSource> tintSources = Minecraft.getInstance().getBlockColors().getTintSources(blockstate);
			int tintSourceCount = tintSources.size();
			if (tintSourceCount == 0)return;

			for (int i = 0; i < tintSourceCount; i++) {
				var source = tintSources.get(i);
				int color = source.colorInWorld(blockstate, level, pos);
				tintValues.add(color);
			}
		}, Content.paintedTrim.get(), Content.invCableFramed.get(), Content.invCableConnectorFramed.get(), Content.invProxy.get());

		LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
			PoseStack ps = ctx.poseStack();
			SubmitNodeCollector snc = ctx.submitNodeCollector();
			ps.pushPose();
			ClientUtil.drawTerminalOutline(ps, snc);
			ClientUtil.drawConfiguratorOutline(ps, snc);
			ps.popPose();
		});

		ClientLoginNetworking.registerGlobalReceiver(StorageMod.id("config"), (mc, handler, buf, fc) -> {
			Config read;
			try (InputStreamReader reader = new InputStreamReader(new ByteBufInputStream(buf))){
				read = StorageMod.gson.fromJson(reader, Config.class);
			} catch (Exception e) {
				StorageMod.LOGGER.warn("Error loading server config", e);
				return CompletableFuture.completedFuture(null);
			}
			StorageMod.CONFIG = read;
			StorageMod.LOGGER.info("Received server config");
			return CompletableFuture.completedFuture(FriendlyByteBufs.empty());
		});

		openTerm = new KeyMapping("key.toms_storage.open_terminal", InputConstants.KEY_B, KeyMapping.Category.GAMEPLAY);
		KeyMappingHelper.registerKeyMapping(openTerm);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null)
				return;

			if(openTerm.consumeClick()) {
				NetworkHandler.openTerminal();
			}
		});

		ItemTooltipCallback.EVENT.register((s, t, c, l) -> {
			ClientUtil.collectExtraTooltips(s, l);
		});

		HudElementRegistry.addLast(Identifier.tryBuild(StorageMod.modid, "configurator_hud"), ClientUtil::drawConfiguratorOverlay);

		//if (StorageMod.polymorph)PolymorphTerminalWidget.register();
	}

	private static void bakeModels(Set<BlockState> states) {
		bindPaintedModel(states, Content.paintedTrim);
		bindPaintedModel(states, Content.invCableFramed);
		bindPaintedModel(states, Content.invProxy);
		bindPaintedModel(states, Content.invCableConnectorFramed);
	}

	private static void bindPaintedModel(Set<BlockState> states, GameObject<? extends Block> block) {
		states.addAll(block.get().getStateDefinition().getPossibleStates());
	}
}
