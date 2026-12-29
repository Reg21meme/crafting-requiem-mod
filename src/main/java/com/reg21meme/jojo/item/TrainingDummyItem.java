package com.reg21meme.jojo.item;

import com.reg21meme.jojo.entity.TrainingDummy;
import com.reg21meme.jojo.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Places a Training Dummy on the block clicked, facing whoever placed it (like an armor stand, but not snapped). */
public class TrainingDummyItem extends Item {
    public TrainingDummyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() == Direction.DOWN) {
            return InteractionResult.FAIL;
        }
        Level level = context.getLevel();
        BlockPos pos = new BlockPlaceContext(context).getClickedPos();
        ItemStack stack = context.getItemInHand();
        EntityType<TrainingDummy> type = ModEntities.TRAINING_DUMMY.get();
        Vec3 bottom = Vec3.atBottomCenterOf(pos);
        AABB space = type.getDimensions().makeBoundingBox(bottom.x, bottom.y, bottom.z);
        if (!level.noCollision(null, space) || !level.getEntities(null, space).isEmpty()) {
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel serverLevel) {
            Player player = context.getPlayer();
            Consumer<TrainingDummy> config = EntityType.createDefaultStackConfig(serverLevel, stack, player);
            TrainingDummy dummy = type.create(serverLevel, config, pos, MobSpawnType.SPAWN_EGG, true, true);
            if (dummy == null) {
                return InteractionResult.FAIL;
            }
            float yaw = context.getRotation() + 180.0f;
            dummy.moveTo(dummy.getX(), dummy.getY(), dummy.getZ(), yaw, 0.0f);
            dummy.setYBodyRot(yaw);
            serverLevel.addFreshEntityWithPassengers(dummy);
            level.playSound(null, dummy.getX(), dummy.getY(), dummy.getZ(), SoundEvents.ARMOR_STAND_PLACE, SoundSource.BLOCKS, 0.75f, 0.8f);
            dummy.gameEvent(GameEvent.ENTITY_PLACE, player);
        }
        stack.shrink(1);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
