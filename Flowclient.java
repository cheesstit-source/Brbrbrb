package me.flowclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = "flowclient", name = "Flowclient", version = "1.1", clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public class Flowclient {

    public static final String MODID = "flowclient";
    public static final String NAME = "Flowclient";
    public static final String VERSION = "1.1";

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final KeyBinding TOGGLE = new KeyBinding("Toggle AutoPlace", Keyboard.KEY_9, "Flowclient");

    private boolean enabled = false;

    // Jump tracking
    private boolean wasOnGround = true;
    private boolean jumped = false;
    private int swings = 0;
    private double startY = 0;
    private boolean placedThisJump = false;

    // Настройка (можно менять командой)
    public static int MIN_SWINGS = 1;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ClientRegistry.registerKeyBinding(TOGGLE);
        MinecraftForge.EVENT_BUS.register(this);

        // Регистрируем команду
        ClientCommandHandler.instance.registerCommand(new CommandFlow());
        
        System.out.println("[Flowclient] Loaded v1.1");
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (TOGGLE.isPressed()) {
            enabled = !enabled;
            sendMessage("AutoPlace " + (enabled ? "§aenabled" : "§cdisabled"));
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!enabled || mc.thePlayer == null || mc.theWorld == null || mc.currentScreen != null) return;

        EntityPlayer player = mc.thePlayer;
        ItemStack held = player.getHeldItem();

        if (held == null || !(held.getItem() instanceof ItemBlock)) return;

        // Считаем твои свинги
        if (player.isSwingInProgress && player.swingProgressInt == 0) {
            swings++;
        }

        // Определение прыжка
        if (player.onGround) {
            wasOnGround = true;
            jumped = false;
            swings = 0;
            placedThisJump = false;
        } else {
            if (wasOnGround) {
                if (player.motionY > 0.0) {
                    jumped = true;
                    startY = player.posY;
                    swings = 0;
                    placedThisJump = false;
                }
                wasOnGround = false;
            }
        }

        if (!jumped || placedThisJump || swings < MIN_SWINGS) return;

        // Более точное окно для последнего пикселя
        if (player.motionY < -0.1 && player.posY < startY + 0.92) {
            tryPlacePrecise(player);
        }
    }

    private void tryPlacePrecise(EntityPlayer player) {
        // Улучшенное смещение под последний пиксель
        double speed = Math.sqrt(player.motionX * player.motionX + player.motionZ * player.motionZ);
        
        // Чем быстрее двигаешься — тем чуть сильнее смещение вперёд
        double forward = 0.28 + (speed * 0.45);
        
        double offsetX = player.motionX * forward;
        double offsetZ = player.motionZ * forward;

        // Небольшое смещение вниз для более точного края
        BlockPos pos = new BlockPos(
                player.posX + offsetX,
                player.posY - 0.98,
                player.posZ + offsetZ
        );

        // Если блок уже есть — пробуем чуть в сторону движения
        if (!mc.theWorld.isAirBlock(pos)) {
            EnumFacing facing = player.getHorizontalFacing();
            pos = pos.offset(facing);
        }

        if (mc.theWorld.isAirBlock(pos)) {
            boolean success = mc.playerController.onPlayerRightClick(
                    player,
                    mc.theWorld,
                    player.getHeldItem(),
                    pos,
                    EnumFacing.UP,
                    new Vec3(0.5, 1.0, 0.5)
            );

            if (success) {
                player.swingItem();
                placedThisJump = true;
            }
        }
    }

    private void sendMessage(String text) {
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new ChatComponentText("§b[Flowclient] §f" + text));
        }
    }
}
