package com.tom.storagemod.inventory.sorting;

import java.lang.ref.SoftReference;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.tom.storagemod.inventory.TerminalItemStack;

public class ComparatorType implements Comparator<TerminalItemStack> {

	private static Map<Item, Integer> makeLookup() {
		var tab = CreativeModeTabs.searchTab();
		var searchItems = tab.getSearchTabDisplayItems();
		populatedFromSearchTab = !searchItems.isEmpty();
		Map<Item, Integer> itemOrderLookup = new HashMap<>();
		int index = 0;
		for (ItemStack stack : searchItems) {
			if (itemOrderLookup.putIfAbsent(stack.getItem(), index) == null) {
				index++;
			}
		}
		for (Item item : BuiltInRegistries.ITEM) {
			if (itemOrderLookup.putIfAbsent(item, index) == null) {
				index++;
			}
		}
		return itemOrderLookup;
	}

	private static SoftReference<Map<Item, Integer>> LOOKUP = new SoftReference<>(null);
	private static long lastAccess;
	private static boolean populatedFromSearchTab;

	public static void clearCache() {
		LOOKUP = new SoftReference<>(null);
		populatedFromSearchTab = false;
	}

	private static Map<Item, Integer> getLookup() {
		var l = LOOKUP.get();
		long now = System.currentTimeMillis();
		if (l == null || (now - lastAccess > 5 * 60 * 1000) || (!populatedFromSearchTab && !CreativeModeTabs.searchTab().getSearchTabDisplayItems().isEmpty())) {
			l = makeLookup();
			LOOKUP = new SoftReference<>(l);
			lastAccess = now;
		}
		return l;
	}

	private final Map<Item, Integer> lookup = getLookup();

	@Override
	public int compare(TerminalItemStack in1, TerminalItemStack in2) {
		int val1 = lookup.getOrDefault(in1.getStack().getItem(), Integer.MAX_VALUE);
		int val2 = lookup.getOrDefault(in2.getStack().getItem(), Integer.MAX_VALUE);
		int cmp = Integer.compare(val1, val2);
		if (cmp != 0)return cmp;
		return in1.getDisplayName().compareTo(in2.getDisplayName());
	}
}