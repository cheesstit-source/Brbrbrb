package me.Flowclient.java

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = "flowclient", name = "Flowclient", version = "1.2", clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public class Flowclient {

    public static final String MODID = "flowclient";
    public static final String NAME = "Flowclient";
    public static final String VERSION = "1.2";

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final KeyBinding TOGGLE = new KeyBinding("Toggle AutoPlace", Keyboard.KEY_9, "Flowclient");

    // ===== НАСТРОЙКИ =====
    // Сколько тиков с кликом ПКМ нужно из последних 20 (20 тиков = 1 секунда).
    // Меняется командой /flow clicks <число>
    public static int MIN_CLICKS = 15;
    // Если кликов не было дольше этого числа тиков - мод сразу перестаёт ставить блоки
    private static final int STOP_AFTER_TICKS = 3;
    // Блоков на подъёме прыжка (по одному за тик)
    private static final int RISE_BLOCKS = 2;
    // Сколько тиков после начала падения мод пробует поставить последний блок
    private static final int FALL_TRIES = 3;

    private boolean enabled = false;

    // ===== СЧЁТЧИК КЛИКОВ =====
    private final boolean[] clickHistory = new boolean[20];
    private int historyIndex = 0;
    private boolean clickedThisTick = false;
    private int ticksSinceClick = 999;

    // ===== СОСТОЯНИЕ ПРЫЖКА =====
    private boolean wasRising = false;
    private boolean inJump = false;
    private int riseBlocks = 0;
    private int fallTicks = 0;
    private boolean fallBlockDone = false;
    private int levelY = 0; // высота, на которой строим мост (уровень пола)

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ClientRegistry.registerKeyBinding(TOGGLE);
        MinecraftForge.EVENT_BUS.register(this);
        ClientCommandHandler.instance.registerCommand(new CommandFlow());
        System.out.println("[Flowclient] Loaded v" + VERSION);
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (TOGGLE.isPressed()) {
            enabled = !enabled;
            wasRising = false;
            inJump = false;
            if (mc.thePlayer != null) {
                levelY = (int) Math.floor(mc.thePlayer.posY) - 1;
            }
            sendMessage("AutoPlace " + (enabled ? "\u00a7aenabled" : "\u00a7cdisabled"));
        }
    }

    // Каждый клик правой кнопкой мыши запоминаем
    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (event.button == 1 && event.buttonstate) {
            clickedThisTick = true;
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        // 1. Записываем, был ли клик в этом тике (работает всегда, даже когда мод выключен)
        clickHistory[historyIndex] = clickedThisTick;
        historyIndex = (historyIndex + 1) % clickHistory.length;
        if (clickedThisTick) {
            ticksSinceClick = 0;
        } else if (ticksSinceClick < 999) {
            ticksSinceClick++;
        }
        clickedThisTick = false;

        if (!enabled || mc.thePlayer == null || mc.theWorld == null) return;
        EntityPlayerSP player = mc.thePlayer;
        if (player.capabilities.isFlying || player.isInWater() || player.isOnLadder()) return;

        // 2. Следим за прыжком. Стоять на земле для работы НЕ нужно:
        // подъём = скорость вверх больше нуля, падение = подъём закончился.
        boolean rising = player.motionY > 0.0;

        if (player.onGround) {
            levelY = (int) Math.floor(player.posY) - 1;
            inJump = false;
        } else if (rising && !wasRising) {
            inJump = true;
            riseBlocks = 0;
            fallTicks = 0;
            fallBlockDone = false;
        }
        wasRising = rising;

        if (!inJump) return;
        if (!rising) fallTicks++;

        // 3. Нужен блок в руке, и не должно быть открытого меню
        if (mc.currentScreen != null) return;
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemBlock)) return;

        // 4. Проверка скорости кликов (15 из 20) и что ты не перестал кликать
        if (countClicks() < MIN_CLICKS || ticksSinceClick > STOP_AFTER_TICKS) return;

        // 5. Максимум ОДИН блок за тик
        if (rising) {
            if (riseBlocks < RISE_BLOCKS && placeBlock(player, held)) {
                riseBlocks++;
            }
        } else if (!fallBlockDone && fallTicks <= FALL_TRIES) {
            if (placeBlock(player, held)) {
                fallBlockDone = true;
            }
        }
    }

    // Сколько тиков из последних 20 был клик ПКМ
    private int countClicks() {
        int n = 0;
        for (boolean clicked : clickHistory) {
            if (clicked) n++;
        }
        return n;
    }

    // Ставит один блок вперёд по ходу движения. Возвращает true, если получилось.
    private boolean placeBlock(EntityPlayerSP player, ItemStack held) {
        // Куда бежим: по скорости игрока, а если почти стоим - по взгляду
        double dx = player.motionX;
        double dz = player.motionZ;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 0.02) {
            double yaw = Math.toRadians(player.rotationYaw);
            dx = -Math.sin(yaw);
            dz = Math.cos(yaw);
            len = 1.0;
        }
        dx /= len;
        dz /= len;

        // Главная сторона движения
        EnumFacing dir;
        if (Math.abs(dx) > Math.abs(dz)) {
            dir = dx > 0 ? EnumFacing.EAST : EnumFacing.WEST;
        } else {
            dir = dz > 0 ? EnumFacing.SOUTH : EnumFacing.NORTH;
        }

        // Идём вперёд от игрока шагами по полблока и ищем пустое место на уровне пола
        BlockPos previous = null;
        for (double t = 0.0; t <= 3.0; t += 0.5) {
            BlockPos target = new BlockPos(player.posX + dx * t, levelY, player.posZ + dz * t);
            if (target.equals(previous)) continue;
            previous = target;

            if (!mc.theWorld.isAirBlock(target)) continue;
            if (clickNeighbour(player, held, target, dir)) return true;
        }
        return false;
    }

    // Кликаем по соседнему блоку так, чтобы новый блок появился в target
    private boolean clickNeighbour(EntityPlayerSP player, ItemStack held, BlockPos target, EnumFacing dir) {
        // Где ищем опору: сзади, снизу, по бокам, спереди
        EnumFacing[] order = {
                dir.getOpposite(), EnumFacing.DOWN, dir.rotateY(), dir.rotateYCCW(), dir
        };

        for (EnumFacing face : order) {
            BlockPos support = target.offset(face);
            if (!mc.theWorld.getBlockState(support).getBlock().getMaterial().isSolid()) continue;

            // Грань опоры, которая смотрит на target, и точка клика в центре этой грани
            EnumFacing side = face.getOpposite();
            Vec3 hit = new Vec3(
                    support.getX() + 0.5 + side.getFrontOffsetX() * 0.5,
                    support.getY() + 0.5 + side.getFrontOffsetY() * 0.5,
                    support.getZ() + 0.5 + side.getFrontOffsetZ() * 0.5
            );

            if (mc.playerController.onPlayerRightClick(player, mc.theWorld, held, support, side, hit)) {
                player.swingItem();
                return true;
            }
        }
        return false;
    }

    private void sendMessage(String text) {
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new ChatComponentText("\u00a7b[Flowclient] \u00a7f" + text));
        }
    }
}
