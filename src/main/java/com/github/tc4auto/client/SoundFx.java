package com.github.tc4auto.client;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class SoundFx {
   private SoundFx() {
   }

   private static void play(SoundEvent sound, float pitch, float volume) {
      if (sound != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            mc.player.playSound(sound, volume, pitch);
         }
      }
   }

   public static void click() {
      play((SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value(), 1.4F, 0.5F);
   }

   public static void modeSwitch() {
      play(SoundEvents.BELL_BLOCK, 0.9F, 0.6F);
   }

   public static void dragEnd() {
      play(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F, 0.4F);
   }

   public static void solveDone() {
      play(SoundEvents.PLAYER_LEVELUP, 1.0F, 0.7F);
   }

   public static void solveFail() {
      play(SoundEvents.GLASS_BREAK, 0.8F, 0.6F);
   }
}
