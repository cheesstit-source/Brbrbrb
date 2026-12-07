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
    
    // Минимальное количество кликов в секунду для активации
    private static final int MIN_CPS = 15;

    private boolean enabled = false;
    private final KeyBinding toggleKey = new KeyBinding("Flowclient вкл/выкл", Keyboard.KEY_9, "Flowclient");
    
    // Список для хранения времени кликов (для проверки CPS)
    private final LinkedList<Long> clicks = new LinkedList<Long>();

    // Переменные тайминга для спид-телли
    private int airTicks = 0;          
    private boolean fallPlaced = false; 

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        // Регистрируем кнопку включения (клавиша 9)
        ClientRegistry.registerKeyBinding(toggleKey);
        // Регистрируем сам класс, чтобы работали события (@SubscribeEvent)
        MinecraftForge.EVENT_BUS.register(this);
    }

    // Считаем клики правой кнопкой мыши
    @SubscribeEvent
    public void onMouse(MouseEvent e) {
        if (e.button == 1 && e.buttonstate) {
            clicks.addLast(System.currentTimeMillis());
        }
    }

    // Проверка: кликает ли игрок с достаточной скоростью (CPS)
    private boolean isClicking() {
        long now = System.currentTimeMillis();
        // Очищаем клики старше 1 секунды
        while (!clicks.isEmpty() && now - clicks.getFirst() > 1000) {
            clicks.removeFirst();
        }
        if (clicks.size() < MIN_CPS) return false;
        // Проверяем, что последний клик был недавно (в последние 150 мс)
        return now - clicks.getLast() <= 150;
    }

    // ГЛАВНЫЙ МЕТОД: Ставит блок и сохраняет ММ (Move Momentum)
    private boolean tryPlace(Minecraft mc, EntityPlayerSP p) {
        // Проверяем, что в руке блок
        if (p.getHeldItem() == null || !(p.getHeldItem().getItem() instanceof ItemBlock)) return false;

        // 1. Принудительно смотрим вниз, иначе блок не поставится под ноги
        p.rotationPitch = 89.0F;

        // 2. Вычисляем координаты блока прямо под ногами
        int x = MathHelper.floor_double(p.posX);
        int y = MathHelper.floor_double(p.posY - 1.0D);
        int z = MathHelper.floor_double(p.posZ);
        BlockPos pos = new BlockPos(x, y, z);

        // Если там уже стоит блок, ничего не делаем
        if (!mc.theWorld.isAirBlock(pos)) return false;

        // 3. МАГИЯ СОХРАНЕНИЯ ММ: Вычисляем точку клика на КРАЮ блока
        float yaw = p.rotationYaw;
        // Смещение 0.3F заставляет ставить блок так, чтобы ты приземлялся на его край, а не в центр
        float hitX = 0.5F + (MathHelper.sin(yaw * 0.017453292F) * 0.3F);
        float hitZ = 0.5F + (-MathHelper.cos(yaw * 0.017453292F) * 0.3F);
        
        // Ограничиваем значения, чтобы не выйти за пределы блока
        hitX = MathHelper.clamp_float(hitX, 0.01F, 0.99F);
        hitZ = MathHelper.clamp_float(hitZ, 0.01F, 0.99F);

        // 4. Отправляем пакет напрямую на сервер (мгновенная постановка без задержек клиента)
        p.sendQueue.addToSendQueue(new C08PacketPlayerBlockPlacement(
                pos,
                EnumFacing.UP.getIndex(),
                p.getHeldItem(),
                hitX, 1.0F, hitZ
        ));

        // Анимация взмаха руки
        p.swingItem();

        // 5. Гасим скорость падения, но не обнуляем её полностью (чтобы сохранить инерцию)
        if (p.motionY < -0.08) {
            p.motionY = -0.08;
        }
        
        return true;
    }

    // Главный тик клиента (выполняется 20 раз в секунду)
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
        
        // Если мод выключен или открыто меню — не работаем
        if (!enabled || mc.currentScreen != null) return;

        // Сброс таймингов, когда игрок на земле
        if (p.onGround) {
            airTicks = 0;
            fallPlaced = false;
            return;
        }
        
        airTicks++;

        // Требуем 15+ CPS, как ты и хотел
        if (!isClicking()) return;

        // ТВОЙ ТАЙМИНГ СПИД-ТЕЛЛИ:
        if (airTicks == 1 || airTicks == 2) {
            // На подъеме (в первые 2 тика после прыжка) ставим блоки
            tryPlace(mc, p);
        } else if (p.motionY < 0 && !fallPlaced) {
            // В падении ставим блок ровно один раз, чтобы "поймать" себя
            if (tryPlace(mc, p)) {
                fallPlaced = true;
            }
        }
    }
}
