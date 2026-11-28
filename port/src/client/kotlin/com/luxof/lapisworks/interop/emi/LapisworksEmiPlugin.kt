package com.luxof.lapisworks.interop.emi

import com.luxof.lapisworks.Lapisworks
import com.luxof.lapisworks.items.AmelStaff
import dev.emi.emi.api.EmiEntrypoint
import dev.emi.emi.api.EmiPlugin
import dev.emi.emi.api.EmiRegistry
import dev.emi.emi.api.recipe.BasicEmiRecipe
import dev.emi.emi.api.recipe.EmiRecipeCategory
import dev.emi.emi.api.render.EmiRenderable
import dev.emi.emi.api.render.EmiTexture
import dev.emi.emi.api.stack.EmiIngredient
import dev.emi.emi.api.stack.EmiStack
import dev.emi.emi.api.widget.WidgetHolder
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.tags.TagKey
import net.minecraft.world.item.ItemStack

@EmiEntrypoint
class LapisworksEmiPlugin : EmiPlugin {
    override fun register(registry: EmiRegistry) {
        val amel = EmiIngredient.of(Lapisworks.amelTag)
        val mindContainer = EmiStack.of(Lapisworks.MIND_ITEM.get())
        val imbuementIcon = EmiStack.of(BuiltInRegistries.ITEM.getValue(Lapisworks.id("staves/incomplete/oak")))
        val imbuement = category(registry, "imbuement", imbuementIcon, amel)
        val mold = category(registry, "mold", icon("amel_molding"), amel)
        val mind = category(registry, "simple_mind_infusion", icon("brain"), mindContainer)
        val recipes = registry.recipeMap

        for (entry in recipes.byType(Lapisworks.recipeType.get())) {
            val recipe = entry.value()
            val id = entry.id().identifier()
            val product = EmiStack.of(recipe.product.value())
            registry.addRecipe(ImbuementDisplay(imbuement, displayId("imbuement", id),
                EmiIngredient.of(recipe.normal), product, EmiIngredient.of(Lapisworks.amelTag, recipe.cost.toLong()),
                recipe.partial.map { EmiStack.of(it.value()) }.orElse(EmiStack.EMPTY),
                notes = listOf(Component.translatable("emi.lapisworks.dust", 2L * recipe.cost))))

            // A partially infused staff can finish for a variable price. Show a valid one-Amel example.
            recipe.partial.ifPresent { item ->
                if (recipe.cost > 1) {
                    val almostFinished = ItemStack(item)
                    AmelStaff.remember(almostFinished, recipe.cost - 1)
                    registry.addRecipe(ImbuementDisplay(imbuement, displayId("finish_imbuement", id),
                        EmiStack.of(almostFinished), product, EmiIngredient.of(Lapisworks.amelTag),
                        notes = listOf(Component.translatable("emi.lapisworks.partial_example", recipe.cost - 1),
                            Component.translatable("emi.lapisworks.dust", 2))))
                }
            }
        }

        for (entry in recipes.byType(Lapisworks.moldingType.get())) {
            val recipe = entry.value()
            registry.addRecipe(MoldDisplay(mold, displayId("mold", entry.id().identifier()),
                EmiIngredient.of(recipe.input), EmiStack.of(recipe.output.value())))
        }

        for (entry in recipes.byType(Lapisworks.mindInfusionType.get())) {
            val recipe = entry.value()
            val choices = recipe.inputs.map { EmiStack.of(it.value().asItem()) }.filterNot { it.isEmpty }
            val output = EmiStack.of(recipe.output.value().asItem())
            if (choices.isEmpty() || output.isEmpty) continue
            val costs = recipe.reagents.map { reagent ->
                EmiIngredient.of(TagKey.create(Registries.ITEM, reagent.tag), reagent.count.toLong())
            }
            val notes = buildList {
                add(Component.translatable("emi.lapisworks.mind_cost"))
                if (recipe.needsEnlightenment) add(Component.translatable("emi.lapisworks.enlightened"))
            }
            registry.addRecipe(MindDisplay(mind, displayId("simple_mind_infusion", entry.id().identifier()),
                EmiIngredient.of(choices), output, costs, mindContainer, notes))
        }
    }

    private fun category(registry: EmiRegistry, path: String, icon: EmiRenderable, workstation: EmiIngredient): EmiRecipeCategory =
        EmiRecipeCategory(Lapisworks.id(path), icon, icon).also {
            registry.addCategory(it)
            registry.addWorkstation(it, workstation)
        }

    private fun displayId(kind: String, recipe: Identifier): Identifier =
        Lapisworks.id("/${kind}/${recipe.namespace}/${recipe.path}")
}

private fun icon(path: String) =
    EmiTexture(Lapisworks.id("textures/gui/emi/$path.png"), 0, 0, 16, 16, 16, 16, 16, 16)

private fun background(path: String, width: Int, height: Int) =
    EmiTexture(Lapisworks.id("textures/gui/emi/$path.png"), 0, 0, width, height)

private class ImbuementDisplay(
    category: EmiRecipeCategory,
    id: Identifier,
    private val source: EmiIngredient,
    private val product: EmiStack,
    private val amel: EmiIngredient,
    private val partial: EmiStack = EmiStack.EMPTY,
    private val notes: List<Component>,
) : BasicEmiRecipe(category, id, 90, 36) {
    init {
        inputs = listOf(source, amel)
        outputs = if (partial.isEmpty) listOf(product) else listOf(product, partial)
    }

    override fun addWidgets(widgets: WidgetHolder) {
        widgets.addTexture(if (partial.isEmpty) FULL else PARTIAL, -4, -4)
        widgets.addSlot(source, 0, 0).drawBack(false)
        widgets.addSlot(amel, 0, 18).drawBack(false)
        widgets.addSlot(product, 72, 0).drawBack(false).recipeContext(this)
        if (!partial.isEmpty) widgets.addSlot(partial, 36, 18).drawBack(false).recipeContext(this)
        widgets.addTooltipText(notes, 23, 0, 44, 18)
    }

    companion object {
        private val FULL = background("imbuement_bg_no_partamel", 98, 44)
        private val PARTIAL = background("imbuement_bg", 98, 44)
    }
}

private class MoldDisplay(
    category: EmiRecipeCategory,
    id: Identifier,
    private val source: EmiIngredient,
    private val product: EmiStack,
) : BasicEmiRecipe(category, id, 18, 64) {
    init {
        inputs = listOf(source)
        outputs = listOf(product)
    }

    override fun addWidgets(widgets: WidgetHolder) {
        widgets.addTexture(BACKGROUND, -4, -4)
        widgets.addSlot(source, 0, 46).drawBack(false)
        widgets.addSlot(product, 0, 0).drawBack(false).recipeContext(this)
    }

    companion object {
        private val BACKGROUND = background("mold_bg", 26, 72)
    }
}

private class MindDisplay(
    category: EmiRecipeCategory,
    id: Identifier,
    private val source: EmiIngredient,
    private val product: EmiStack,
    private val costs: List<EmiIngredient>,
    mind: EmiStack,
    private val notes: List<Component>,
) : BasicEmiRecipe(category, id, 56, 88) {
    init {
        inputs = listOf(source) + costs
        catalysts = listOf(mind)
        outputs = listOf(product)
    }

    override fun addWidgets(widgets: WidgetHolder) {
        widgets.addTexture(BACKGROUND, -4, -4)
        widgets.addSlot(source, 19, 28).drawBack(false)
        widgets.addSlot(product, 19, 0).drawBack(false).recipeContext(this)
        costs.forEachIndexed { index, cost -> widgets.addSlot(cost, index * 19, 70).drawBack(false) }
        widgets.addTooltipText(notes, 19, 47, 18, 22)
    }

    companion object {
        private val BACKGROUND = background("smindinfusion_bg", 64, 96)
    }
}
