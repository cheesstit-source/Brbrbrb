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

    private int airTicks = 0;          // сколько тиков игрок в воздухе
    private boolean fallPlaced = false; // поставили ли блок при падении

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

    // true, если ты кликаешь прямо сейчас и скорость не ниже MIN_CPS
    private boolean isClicking() {
        long now = System.currentTimeMillis();
        while (!clicks.isEmpty() && now - clicks.getFirst() > 1000) {
            clicks.removeFirst();
        }
        if (clicks.size() < MIN_CPS) return false;
        return now - clicks.getLast() <= 150;
    }

    // Ставит блок туда, куда смотрит прицел
    private boolean tryPlace(Minecraft mc, EntityPlayerSP p) {
        if (p.getHeldItem() == null || !(p.getHeldItem().getItem() instanceof ItemBlock)) return false;
        MovingObjectPosition hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return false;

        BlockPos target = hit.getBlockPos().offset(hit.sideHit);
        if (!mc.theWorld.isAirBlock(target)) return false;

        if (mc.playerController.onPlayerRightClick(p, mc.theWorld, p.getHeldItem(),
                hit.getBlockPos(), hit.sideHit, hit.hitVec)) {
            p.swingItem();
            return true;
        }
        return false;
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

        // На земле ничего не ставим, сбрасываем счётчики прыжка
        if (p.onGround) {
            airTicks = 0;
            fallPlaced = false;
            return;
        }
        airTicks++;

        // Только пока ты кликаешь 15+ раз в секунду
        if (!isClicking()) return;

        if (airTicks == 1 || airTicks == 2) {
            // подъём: по одному блоку в два тика подряд
            tryPlace(mc, p);
        } else if (p.motionY < 0 && !fallPlaced) {
            // падение: ещё один блок, чтобы оттолкнуться от него
            if (tryPlace(mc, p)) fallPlaced = true;
        }
    }
}
