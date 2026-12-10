package com.tom.storagemod.client;

import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;

import com.tom.storagemod.StorageMod;

public class CustomRenderTypes {
	public static final LineRenderPipelineVariant TRANSLUCENT_ALWAYS = new LineRenderPipelineVariant(
			"translucent_no_depth_write", new ColorTargetState(BlendFunction.TRANSLUCENT), new DepthStencilState(CompareOp.ALWAYS_PASS, false), true
			);

	public static final RenderType LINES_NO_DEPTH = RenderType.create(
			StorageMod.modid + ":lines_no_depth",
			RenderSetup.nonOitBuilder(RenderPipelines.lines(new RenderPipelines.LinesParameters(TRANSLUCENT_ALWAYS, null)))
			.setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
			.createRenderSetup()
			);

	public static RenderType linesNoDepth() {
		return LINES_NO_DEPTH;
	}
}
