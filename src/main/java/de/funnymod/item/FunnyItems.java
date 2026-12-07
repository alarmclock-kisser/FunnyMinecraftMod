package de.funnymod.item;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import eu.pb4.polymer.core.api.item.SimplePolymerItem;

import de.funnymod.FunnyMod;

import java.util.function.Function;

public class FunnyItems {

	// Der Bananen-Keks: essbar, 5 Hungerpunkte. 🍌🍪
	public static final Item BANANA_COOKIE = register(
			"banana_cookie",
			settings -> new SimplePolymerItem(settings, Items.COOKIE, true),
			new Item.Properties()
					.food(new FoodProperties.Builder()
							.nutrition(5)
							.saturationModifier(0.3f)
							.build())
					.stacksTo(64)
	);

	// Die Banane: Zutat für den Bananen-Keks und ein kleiner Snack.
	public static final Item BANANA = register(
			"banana",
			settings -> new SimplePolymerItem(settings, Items.APPLE, true),
			new Item.Properties()
					.food(new FoodProperties.Builder()
							.nutrition(2)
							.saturationModifier(0.2f)
							.build())
					.stacksTo(64)
	);

	public static <T extends Item> T register(String name, Function<Item.Properties, T> itemFactory, Item.Properties settings) {
		// Create the item key.
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(FunnyMod.MOD_ID, name));

		// Create the item instance.
		T item = itemFactory.apply(settings.setId(itemKey));

		// Register the item.
		Registry.register(BuiltInRegistries.ITEM, itemKey, item);

		return item;
	}

	public static void initialize() {
		// Banane und Bananen-Keks in die Essen-Creative-Tab einsortieren.
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS)
				.register((creativeTab) -> {
					creativeTab.accept(BANANA);
					creativeTab.accept(BANANA_COOKIE);
				});

		// Bananen als erneuerbare Drops von Dschungelblättern.
		BananaDropHandler.register();
	}
}
