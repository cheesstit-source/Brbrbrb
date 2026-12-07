package com.flow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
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

    // АВТО-ПЛЕЙС: ставит блок под ноги, вычисляя точку клика по твоим координатам (камеру не трогает)
    private boolean tryPlace(Minecraft mc, EntityPlayerSP p) {
        if (p.getHeldItem() == null || !(p.getHeldItem().getItem() instanceof ItemBlock)) return false;

        // Координаты блока под ногами
        int x = MathHelper.floor_double(p.posX);
        int y = MathHelper.floor_double(p.posY - 1.0D);
        int z = MathHelper.floor_double(p.posZ);
        BlockPos pos = new BlockPos(x, y, z);

        // Если там не воздух, не ставим
        if (!mc.theWorld.isAirBlock(pos)) return false;

        // Вычисляем точку клика на основе твоих реальных координат.
        // Это заставляет блок ставиться ровно в тот пиксель, где ты находишься.
        // Если ты на краю - блок ставится на край.
        float hitX = (float) (p.posX - x);
        float hitZ = (float) (p.posZ - z);

        // Ограничиваем значения, чтобы не выйти за пределы блока и не крашнуть игру
        hitX = MathHelper.clamp_float(hitX, 0.01F, 0.99F);
        hitZ = MathHelper.clamp_float(hitZ, 0.01F, 0.99F);

        // Отправляем пакет напрямую на сервер (мгновенная постановка без задержки клиента)
        p.sendQueue.addToSendQueue(new C08PacketPlayerBlockPlacement(
                pos,
                EnumFacing.UP.getIndex(), // Ставим на верхнюю грань
                p.getHeldItem(),
                hitX, 1.0F, hitZ
        ));

        p.swingItem(); // Анимация руки
        return true;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP p = mc.thePlayer;
        if (p == null || mc.theWorld == null) return;

        // Переключение мода на клавишу 9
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

        // ТВОЙ ТАЙМИНГ (из твоего изначального кода)
        if (airTicks == 1 || airTicks == 2) {
            // подъём: по одному блоку в два тика подряд
            tryPlace(mc, p);
        } else if (p.motionY < 0 && !fallPlaced) {
            // падение: ещё один блок, чтобы оттолкнуться от него
            if (tryPlace(mc, p)) {
                fallPlaced = true;
            }
        }
    }
}
