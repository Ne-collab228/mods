//? if <1.21.2
package studio.hvoya.core.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Строка поиска книги рецептов не входит в children экрана.
@Mixin(RecipeBookComponent.class)
public interface RecipeBookAccessor {
    @Accessor("searchBox")
    EditBox __MOD_ID__$search();
}
//? end
