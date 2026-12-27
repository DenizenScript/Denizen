package com.denizenscript.denizen.nms.v26_4.helpers;

import com.denizenscript.denizen.Denizen;
import com.denizenscript.denizen.nms.interfaces.BlockHelper;
import com.denizenscript.denizen.nms.util.PlayerProfile;
import com.denizenscript.denizen.nms.v26_4.Handler;
import com.denizenscript.denizen.nms.v26_4.impl.ProfileEditorImpl;
import com.denizenscript.denizen.objects.EntityTag;
import com.denizenscript.denizencore.objects.Mechanism;
import com.denizenscript.denizencore.utilities.ReflectionHelper;
import com.denizenscript.denizencore.utilities.debugging.Debug;
import com.google.common.collect.Iterables;
import com.mojang.authlib.GameProfile;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import org.bukkit.Instrument;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.Skull;
import org.bukkit.craftbukkit.CraftChunk;
import org.bukkit.craftbukkit.CraftRegistry;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.block.CraftBlockEntityState;
import org.bukkit.craftbukkit.block.CraftCreatureSpawner;
import org.bukkit.craftbukkit.block.CraftSkull;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Field;
import java.util.Optional;

public class BlockHelperImpl implements BlockHelper {

    public static final Field craftBlockEntityState_tileEntity;
    public static final Field craftBlockEntityState_snapshot = ReflectionHelper.getFields(CraftBlockEntityState.class).get("snapshot");
    public static final Field craftSkull_profile = ReflectionHelper.getFields(CraftSkull.class).get("profile");

    static {
        Field blockEntityField = ReflectionHelper.getFields(CraftBlockEntityState.class).getNoCheck("blockEntity");
        if (blockEntityField == null) {
            blockEntityField = ReflectionHelper.getFields(CraftBlockEntityState.class).get("tileEntity");
        }
        craftBlockEntityState_tileEntity = blockEntityField;
    }

    public static final MethodHandle CRAFT_BLOCK_GET_STATE = Handler.reflectPaperRenamed(CraftBlock.class, "getNMS", "getBlockState");

    public static BlockState getNMSState(Block block) {
        try {
            return (BlockState) CRAFT_BLOCK_GET_STATE.invokeExact((CraftBlock) block);
        }
        catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void applyPhysics(Location location) {
        ((CraftWorld) location.getWorld()).getHandle().updateNeighborsAt(Handler.toBlockPos(location), CraftMagicNumbers.getBlock(location.getBlock().getType()));
    }

    public static <T extends BlockEntity> T getTE(CraftBlockEntityState<T> cbs) {
        try {
            return (T) craftBlockEntityState_tileEntity.get(cbs);
        }
        catch (IllegalAccessException e) {
            Debug.echoError(e);
        }
        return null;
    }

    @Override
    public PlayerProfile getPlayerProfile(Skull skull) {
        ResolvableProfile profile = getTE(((CraftSkull) skull)).owner;
        if (profile == null) {
            return null;
        }
        com.mojang.authlib.properties.Property property = Iterables.getFirst(profile.partialProfile().properties().get("textures"), null);
        return new PlayerProfile(profile.name().orElse(null), ProfileEditorImpl.getUUID(profile), property != null ? property.value() : null);
    }

    @Override
    public void setPlayerProfile(Skull skull, PlayerProfile playerProfile) {
        GameProfile gameProfile = ProfileEditorImpl.getGameProfile(playerProfile);
        try {
            craftSkull_profile.set(skull, ResolvableProfile.createResolved(gameProfile));
        }
        catch (Throwable ex) {
            Debug.echoError(ex);
        }
        skull.update();
    }

    public static final MethodHandle CRAFT_BLOCK_GET_LEVEL = Handler.reflectPaperRenamed(CraftBlock.class, "getHandle", "getLevel");

    public BlockEntity getBlockEntity(Block block) {
        CraftBlock craftBlock = ((CraftBlock) block);
        try {
            return ((LevelAccessor) CRAFT_BLOCK_GET_LEVEL.invokeExact(craftBlock)).getBlockEntity(craftBlock.getPosition());
        }
        catch (Throwable e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public CompoundBinaryTag getNbtData(Block block) {
        BlockEntity nmsBlockEntity = getBlockEntity(block);
        if (nmsBlockEntity != null) {
            CompoundTag compound = nmsBlockEntity.saveWithFullMetadata(CraftRegistry.getMinecraftRegistry());
            return NBTAdapter.toAPI(compound);
        }
        return null;
    }

    @Override
    public void setNbtData(Block block, CompoundBinaryTag ctag) {
        CompoundTag nmsData = NBTAdapter.toNMS(ctag);
        nmsData.putInt("x", block.getX());
        nmsData.putInt("y", block.getY());
        nmsData.putInt("z", block.getZ());
        Handler.useValueInput(nmsData, getBlockEntity(block)::loadWithComponents);
    }

    @Override
    public boolean setBlockResistance(Material material, float resistance) {
        net.minecraft.world.level.block.Block block = CraftMagicNumbers.getBlock(material);
        if (block == null) {
            return false;
        }
        ReflectionHelper.setFieldValue(net.minecraft.world.level.block.state.BlockBehaviour.class, "explosionResistance", block, resistance);
        return true;
    }

    @Override
    public float getBlockResistance(Material material) {
        net.minecraft.world.level.block.Block block = CraftMagicNumbers.getBlock(material);
        if (block == null) {
            return 0;
        }
        return ReflectionHelper.getFieldValue(net.minecraft.world.level.block.state.BlockBehaviour.class, "explosionResistance", block);
    }

    public static final MethodHandle MATERIAL_PUSH_REACTION_SETTER = ReflectionHelper.getFinalSetterForFirstOfType(BlockBehaviour.BlockStateBase.class, PushReaction.class);

    public static final MethodHandle BLOCK_STRENGTH_SETTER = ReflectionHelper.getFinalSetterForFirstOfType(net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase.class, float.class); // destroySpeed

    public net.minecraft.world.level.block.state.BlockState getMaterialBlockState(Material bukkitMaterial) {
        net.minecraft.world.level.block.Block nmsBlock = CraftMagicNumbers.getBlock(bukkitMaterial);
        return nmsBlock != null ? nmsBlock.defaultBlockState() : null;
    }

    @Override
    public void setPushReaction(Material mat, PistonPushReaction reaction) {
        try {
            MATERIAL_PUSH_REACTION_SETTER.invoke(getMaterialBlockState(mat), PushReaction.values()[reaction.ordinal()]);
        }
        catch (Throwable ex) {
            Debug.echoError(ex);
        }
    }

    @Override
    public float getBlockStrength(Material mat) {
        return getMaterialBlockState(mat).destroySpeed;
    }

    @Override
    public void setBlockStrength(Material mat, float strength) {
        try {
            BLOCK_STRENGTH_SETTER.invoke(getMaterialBlockState(mat), strength);
        }
        catch (Throwable ex) {
            Debug.echoError(ex);
        }
    }

    @Override
    public void doRandomTick(Location location) {
        BlockPos pos = Handler.toBlockPos(location);
        ChunkAccess nmsChunk = ((CraftChunk) location.getChunk()).getHandle(ChunkStatus.FULL);
        net.minecraft.world.level.block.state.BlockState nmsBlock = nmsChunk.getBlockState(pos);
        ServerLevel nmsWorld = ((CraftWorld) location.getWorld()).getHandle();
        if (nmsBlock.isRandomlyTicking()) {
            nmsBlock.randomTick(nmsWorld, pos, nmsWorld.getRandom());
        }
        FluidState fluid = nmsBlock.getFluidState();
        if (fluid.isRandomlyTicking()) {
            fluid.animateTick(nmsWorld, pos, nmsWorld.getRandom());
        }
    }

    @Override
    public Instrument getInstrumentFor(Material mat) {
        return Instrument.values()[getMaterialBlockState(mat).instrument().ordinal()];
    }

    @Override
    public int getExpDrop(Block block, org.bukkit.inventory.ItemStack item) {
        net.minecraft.world.level.block.Block blockType = CraftMagicNumbers.getBlock(block.getType());
        if (blockType == null) {
            return 0;
        }
        if (Denizen.supportsPaper) {
            try {
                GET_PAPER_EXP_DROP = ReflectionHelper.getMethodHandle(net.minecraft.world.level.block.Block.class, "getExpDrop",
                        BlockState.class, ServerLevel.class, BlockPos.class, net.minecraft.world.item.ItemStack.class, boolean.class);
                return (int) GET_PAPER_EXP_DROP.invoke(blockType, getNMSState(block), ((CraftBlock) block).getCraftWorld().getHandle(), ((CraftBlock) block).getPosition(), item != null ? CraftItemStack.asNMSCopy(item) : null, true);
            }
            catch (Throwable e) {
                Debug.echoError(e);
                return 0;
            }
        }
        else {
            return blockType.getExpDrop(getNMSState(block), ((CraftBlock) block).getCraftWorld().getHandle(),
                    ((CraftBlock) block).getPosition(), item != null ? CraftItemStack.asNMSCopy(item) : null, true, null);
        }
    }

    public static MethodHandle GET_PAPER_EXP_DROP;

    @Override
    public void setSpawnerSpawnedType(CreatureSpawner spawner, EntityTag entity) {
        spawner.setSpawnedType(entity.getBukkitEntityType());
        if (entity.getWaitingMechanisms() == null || entity.getWaitingMechanisms().size() == 0) {
            return;
        }
        try {
            // Wrangle a fake entity
            // TODO: 1.21.6: seems to have a bug where the "Pos" value being set prevents it from spawning?
            org.bukkit.entity.Entity bukkitEntity = ((CraftWorld) spawner.getWorld()).createEntity(spawner.getLocation(), entity.getBukkitEntityType().getEntityClass());
            Entity nmsEntity = ((CraftEntity) bukkitEntity).getHandle();
            EntityTag entityTag = new EntityTag(bukkitEntity);
            entityTag.isFake = true;
            entityTag.isFakeValid = true;
            for (Mechanism mechanism : entity.getWaitingMechanisms()) {
                entityTag.safeAdjustDuplicate(mechanism);
            }
            nmsEntity.unsetRemoved();
            // Store it into the spawner
            SpawnerBlockEntity nmsSnapshot = (SpawnerBlockEntity) craftBlockEntityState_snapshot.get(spawner);
            Handler.useValueOutput(nmsSnapshot.getSpawner().nextSpawnData.getEntityToSpawn(), nmsEntity::saveWithoutId);
        }
        catch (Throwable ex) {
            Debug.echoError(ex);
        }
    }

    @Override
    public void setSpawnerCustomRules(CreatureSpawner spawner, int skyMin, int skyMax, int blockMin, int blockMax) {
        try {
            CraftCreatureSpawner bukkitSpawner = (CraftCreatureSpawner) spawner;
            SpawnerBlockEntity nmsSnapshot = (SpawnerBlockEntity) craftBlockEntityState_snapshot.get(bukkitSpawner);
            BaseSpawner nmsSpawner = nmsSnapshot.getSpawner();
            SpawnData toSpawn = nmsSpawner.nextSpawnData;
            SpawnData.CustomSpawnRules rules = skyMin == -1 ? null : new SpawnData.CustomSpawnRules(new InclusiveRange<>(skyMin, skyMax), new InclusiveRange<>(blockMin, blockMax));
            nmsSpawner.nextSpawnData = new SpawnData(toSpawn.entityToSpawn(), Optional.ofNullable(rules), toSpawn.equipment());
            nmsSpawner.spawnPotentials = WeightedList.of();
        }
        catch (Throwable ex) {
            Debug.echoError(ex);
        }
    }
}
