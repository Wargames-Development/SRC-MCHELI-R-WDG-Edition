package mcheli.ship;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.util.UUID;

/** One high-water mark per transferred aircraft. No inventory or second copy of the aircraft. */
public final class MCH_HangarTransfers extends WorldSavedData {
    private static final String KEY = "mcheli_hangar_transfers";
    static final String CYCLE = "MCHHangarCycle";
    private NBTTagCompound completed = new NBTTagCompound();

    public MCH_HangarTransfers(String name) {
        super(name);
    }

    static MCH_HangarTransfers get(World world) {
        MCH_HangarTransfers data = (MCH_HangarTransfers) world.perWorldStorage.loadData(MCH_HangarTransfers.class, KEY);
        if (data == null) {
            data = new MCH_HangarTransfers(KEY);
            world.perWorldStorage.setData(KEY, data);
        }
        return data;
    }

    static UUID id(NBTTagCompound bay) {
        NBTTagCompound data = bay.getCompoundTag("Aircraft");
        return new UUID(data.getLong("UUIDMost"), data.getLong("UUIDLeast"));
    }

    boolean used(NBTTagCompound bay) {
        return completedCycles(id(bay)) > bay.getLong(CYCLE);
    }

    long completedCycles(UUID id) {
        return completed.getLong(id.toString());
    }

    void complete(NBTTagCompound bay) {
        if (used(bay)) return;
        completed.setLong(id(bay).toString(), bay.getLong(CYCLE) + 1);
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        completed = (NBTTagCompound) tag.getCompoundTag("Completed").copy();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        tag.setTag("Completed", completed.copy());
    }
}
