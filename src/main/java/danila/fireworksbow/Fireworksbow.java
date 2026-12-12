package danila.fireworksbow;


import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.util.function.Predicate;

@Mod(Fireworksbow.MODID)
public class Fireworksbow {
    public static final String MODID = "fireworksbow";
    public Fireworksbow(IEventBus bus) {
       var items = DeferredRegister.createItems(MODID);
       items.registerItem("firework_bow",properties -> new BowItem(
               properties.durability(400)
                       .component(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("bow"))
                       .component(DataComponents.ITEM_NAME, Component.literal("fireworks bow"))
       ){
           @Override
           public Predicate <ItemStack> getAllSupportedProjectiles(){
               return stack -> stack.is(Items.FIREWORK_ROCKET);

           }
           @Override
           public ItemStack getDefaultCreativeAmmo(@Nullable Player player, ItemStack bow) {
               return new ItemStack(Items.FIREWORK_ROCKET);
           }
           @Override
           protected Projectile createProjectile(
                   Level level , LivingEntity shooter,
                   ItemStack bow,ItemStack ammoStack,
                   boolean critical
                   ){
               return new FireworkRocketEntity(level,ammoStack,shooter,
                       shooter.getX(),shooter.getEyeY()-0.15,shooter.getZ(),true);
           }
       });
       items.register(bus);
    }
}
