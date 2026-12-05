package com.flow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = "flowclient", name = "Flowclient", version = "1.0")
public class Flowclient {
    private boolean enabled = false;
    private final KeyBinding toggleKey =
        new KeyBinding("Flowclient вкл/выкл", Keyboard.KEY_9, "Flowclient");
    private final boolean[] window = new boolean[20];
    private int idx = 0;

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        ClientRegistry.registerKeyBinding(toggleKey);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null || mc.theWorld == null) return;

        if (toggleKey.isPressed()) {
            enabled = !enabled;
            p.addChatMessage(new ChatComponentText("Flowclient: " + (enabled ? "ВКЛ" : "ВЫКЛ")));
        }
        if (!enabled) return;

        window[idx] = Math.hypot(p.motionX, p.motionZ) > 0.1;
        idx = (idx + 1) % 20;
        int active = 0;
        for (boolean b : window) if (b) active++;
        if (active < 16) return;

        if (p.getHeldItem() == null || !(p.getHeldItem().getItem() instanceof ItemBlock)) return;

        BlockPos next = new BlockPos(p.posX + p.motionX, p.posY - 1, p.posZ + p.motionZ);
        MovingObjectPosition hit = mc.objectMouseOver;
        if (mc.theWorld.isAirBlock(next) && hit != null
                && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            if (mc.playerController.onPlayerRightClick(p, mc.theWorld, p.getHeldItem(),
                    hit.getBlockPos(), hit.sideHit, hit.hitVec)) {
                p.swingItem();
            }
        }
    }
}
