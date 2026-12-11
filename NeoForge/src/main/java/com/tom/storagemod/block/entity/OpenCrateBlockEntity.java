package com.tom.storagemod.block.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import com.tom.storagemod.Content;
import com.tom.storagemod.util.TickerUtil.TickableServer;

public class OpenCrateBlockEntity extends BlockEntity implements TickableServer {
	private List<ItemEntity> items = new ArrayList<>();
	private Handler handler = new Handler();

	public OpenCrateBlockEntity(BlockPos pos, BlockState state) {
		super(Content.openCrateBE.get(), pos, state);
	}

	@Override
	public void updateServer() {
		if(level.getGameTime() % 5 == Math.abs(worldPosition.hashCode()) % 5){
			BlockState state = level.getBlockState(worldPosition);
			Direction f = state.getValue(BlockStateProperties.FACING);
			BlockPos p = worldPosition.relative(f);
			items = level.getEntitiesOfClass(ItemEntity.class, new AABB(p));
		}
	}

	public ResourceHandler<ItemResource> getHandler() {
		return handler;
	}

	private class State {
		private ItemStack spawn;
		private ItemEntity entity;
		private int remove;
	}

	private class Handler extends SnapshotJournal<List<State>> implements ResourceHandler<ItemResource> {
		private List<State> state = new ArrayList<>();

		@Override
		public int size() {
			return items.size() + 1;
		}

		@Override
		public ItemResource getResource(int index) {
			if (items.size() > index){
				ItemEntity ent = items.get(index);
				if(ent.isAlive())return ItemResource.of(ent.getItem());
				else return ItemResource.EMPTY;
			} else return ItemResource.EMPTY;
		}

		@Override
		public long getAmountAsLong(int index) {
			if (items.size() > index){
				ItemEntity ent = items.get(index);
				if(ent.isAlive())return ent.getItem().getCount();
			}
			return 0;
		}

		@Override
		public long getCapacityAsLong(int index, ItemResource resource) {
			return 64;
		}

		@Override
		public boolean isValid(int index, ItemResource resource) {
			return index == items.size();
		}

		@Override
		public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
			if (amount < 1) return 0;
			updateSnapshots(transaction);
			State state = new State();
			state.spawn = resource.toStack(amount);
			this.state.add(state);
			return amount;
		}

		@Override
		public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
			if (amount < 1)return 0;
			int ext = 0;
			for (ItemEntity e : new ArrayList<>(items)) {
				if(resource.matches(e.getItem()) && e.isAlive()) {
					ext += extract0(e, amount - ext, transaction);
					if(ext == amount)break;
				}
			}
			return ext;
		}

		private long extract0(ItemEntity ent, int maxAmount, TransactionContext transaction) {
			if (maxAmount < 1)return 0;
			if (ent == null)return 0;
			updateSnapshots(transaction);
			State state = new State();
			state.entity = ent;
			state.remove = Math.min(maxAmount, ent.getItem().getCount());
			this.state.add(state);
			return state.remove;
		}

		@Override
		protected List<State> createSnapshot() {
			return new ArrayList<>(state);
		}

		@Override
		protected void revertToSnapshot(List<State> snapshot) {
			this.state = new ArrayList<>(snapshot);
		}

		@Override
		protected void onRootCommit(List<State> originalState) {
			if(!state.isEmpty()) {
				state.forEach(s -> {
					if(s.spawn != null) {
						BlockState state = level.getBlockState(worldPosition);
						Direction f = Direction.UP;
						if(state.getBlock() == Content.openCrate.get())f = state.getValue(BlockStateProperties.FACING);
						BlockPos p = worldPosition.relative(f);
						ItemEntity entityitem = new ItemEntity(level, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, s.spawn);
						entityitem.setDefaultPickUpDelay();
						entityitem.setDeltaMovement(Vec3.ZERO);
						level.addFreshEntity(entityitem);
						items.add(entityitem);
					} else if(s.entity != null) {
						s.entity.getItem().split(s.remove);
						if(s.entity.getItem().isEmpty())s.entity.discard();
					}
				});
			}
			state = new ArrayList<>();
		}
	}
}
