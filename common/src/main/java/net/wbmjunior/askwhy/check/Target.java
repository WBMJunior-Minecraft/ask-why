package net.wbmjunior.askwhy.check;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What the player is looking at: an entity, or a block and the face they look at. */
public record Target(@Nullable Entity entity, @Nullable BlockPos pos, @Nullable Direction face) {
    public static final Target NOTHING = new Target(null, null, null);

    public boolean isEntity() {
        return entity != null;
    }

    public boolean isBlock() {
        return pos != null;
    }

    /** Ray-casts from the player's eyes, the same way for every caller, up to {@code range} blocks. */
    public static Target find(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult blockHit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDistSqr = blockHit.getType() == HitResult.Type.MISS ? range * range : blockHit.getLocation().distanceToSqr(eye);
        Vec3 entityEnd = eye.add(look.scale(Math.sqrt(blockDistSqr)));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(player, eye, entityEnd, box,
                e -> !e.isSpectator() && e.isPickable() && e != player, blockDistSqr);
        if (entityHit != null) return new Target(entityHit.getEntity(), null, null);
        if (blockHit.getType() == HitResult.Type.BLOCK) return new Target(null, blockHit.getBlockPos(), blockHit.getDirection());
        return NOTHING;
    }

    public static Target block(BlockPos pos, Direction face) {
        return new Target(null, pos, face);
    }

    public static Target of(Entity entity) {
        return new Target(entity, null, null);
    }
}
