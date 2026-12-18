package dev.js.mtrheadlight.machine;

public interface MachineConfigurable {
   MachineConfig machineConfig();

   void applyMachineConfig(MachineConfig var1);

   default boolean machineConfigured() {
      return false;
   }

   default void applyMachineMode(int mode) {
   }
}
