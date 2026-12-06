package com.flow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.util.LinkedList;

@Mod(modid = "flowclient", name = "Flowclient", version = "1.0")
public class Flowclient {
    // Минимум кликов ПКМ в секунду, при котором мод работает
    private static final int MIN_CPS = 15;

    private boolean enabled = false;
    private final KeyBinding toggleKey =
        new KeyBinding("Flowclient вкл/выкл", Keyboard.KEY_9, "Flowclient");
    private final LinkedList<Long> clicks = new LinkedList<Long>();

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        ClientRegistry.registerKeyBinding(toggleKey);
        MinecraftForge.EVENT_BUS.register(this);
    }

    // Считаем каждое нажатие правой кнопки мыши
    @SubscribeEvent
    public void onMouse(MouseEvent e) {
        if (e.button == 1 && e.buttonstate) {
            clicks.addLast(System.currentTimeMillis());
        }
    }

    private int getCps() {
        long now = System.currentTimeMillis();
        while (!clicks.isEmpty() && now - clicks.getFirst() > 1000) {
            clicks.removeFirst();
        }
        return clicks.size();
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
        if (!enabled || mc.currentScreen != null) return;

        // 1) ПКМ должна быть зажата
        if (!mc.gameSettings.keyBindUseItem.isKeyDown()) return;
        // 2) Скорость кликов не ниже MIN_CPS в секунду
        if (getCps() < MIN_CPS) return;
        // 3) Стоим на земле (в прыжке не ставим)
        if (!p.onGround) return;
        // 4) В руке блок
        if (p.getHeldItem() == null || !(p.getHeldItem().getItem() instanceof ItemBlock)) return;

        // 5) Ставим только на самом краю: следующий тик под ногами будет воздух
        BlockPos next = new BlockPos(p.posX + p.motionX, p.posY - 1, p.posZ + p.motionZ);
        if (!mc.theWorld.isAirBlock(next)) return;

        MovingObjectPosition hit = mc.objectMouseOver;
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            if (mc.playerController.onPlayerRightClick(p, mc.theWorld, p.getHeldItem(),
                    hit.getBlockPos(), hit.sideHit, hit.hitVec)) {
                p.swingItem();
            }
        }
    }
}
