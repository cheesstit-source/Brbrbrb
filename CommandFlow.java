package me.flowclient;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;

public class CommandFlow extends CommandBase {

    @Override
    public String getCommandName() {
        return "flow";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/flow clicks <1-20>";
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 2 && args[0].equalsIgnoreCase("clicks")) {
            try {
                int value = Integer.parseInt(args[1]);
                if (value < 1) value = 1;
                if (value > 20) value = 20;

                Flowclient.MIN_CLICKS = value;
                sender.addChatMessage(new ChatComponentText("\u00a7b[Flowclient] \u00a7fМинимум кликов: \u00a7a" + value + "\u00a7f из 20"));
            } catch (NumberFormatException e) {
                sender.addChatMessage(new ChatComponentText("\u00a7c[Flowclient] Нужно число"));
            }
        } else {
            sender.addChatMessage(new ChatComponentText("\u00a7b[Flowclient] \u00a7fИспользование: /flow clicks <1-20> (сейчас " + Flowclient.MIN_CLICKS + ")"));
        }
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }
}
