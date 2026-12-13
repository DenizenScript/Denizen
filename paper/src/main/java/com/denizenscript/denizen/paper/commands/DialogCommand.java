package com.denizenscript.denizen.paper.commands;

import com.denizenscript.denizen.objects.PlayerTag;
import com.denizenscript.denizen.paper.scripts.containers.DialogScriptContainer;
import com.denizenscript.denizen.tags.BukkitTagContext;
import com.denizenscript.denizen.utilities.Utilities;
import com.denizenscript.denizencore.exceptions.InvalidArgumentsRuntimeException;
import com.denizenscript.denizencore.objects.core.ScriptTag;
import com.denizenscript.denizencore.scripts.ScriptEntry;
import com.denizenscript.denizencore.scripts.commands.AbstractCommand;
import com.denizenscript.denizencore.scripts.commands.generator.*;
import com.denizenscript.denizencore.utilities.debugging.Debug;
import io.papermc.paper.dialog.Dialog;

import java.util.List;

public class DialogCommand extends AbstractCommand {

    public DialogCommand() {
        setName("dialog");
        setSyntax("dialog [show/close] (<script>) (targets:<player>|...) (per_player)");
        setRequiredArguments(1, 4);
        autoCompile();
        isProcedural = false;
    }

    // <--[command]
    // @Name Dialog
    // @Syntax dialog [show/close] (<script>) (targets:<player>|...) (per_player)
    // @Required 1
    // @Maximum 4
    // @Short Shows or closes a dialog for players.
    // @Group player
    // @Plugin Paper
    //
    // @Description
    // Shows or closes a dialog for the specified players.
    // Requires MC 1.21+.
    //
    // Use 'show' with a dialog script name to display the dialog to the target player(s).
    // Use 'close' to close any dialog currently open for the target player(s).
    //
    // If no 'targets' are specified, defaults to the linked player.
    //
    // See <@link language Dialog Script Containers> for how to define dialog scripts.
    //
    // @Tags
    // None
    //
    // @Usage
    // Use to show a dialog script to the current player.
    // - dialog show my_dialog
    //
    // @Usage
    // Use to show the same dialog to all online players.
    // - dialog show my_dialog targets:<server.online_players>
    //
    // @Usage
    // Use to show a dialog script to all online players, per-player.
    // - dialog show my_dialog targets:<server.online_players> per_player
    //
    // @Usage
    // Use to close the dialog for the current player.
    // - dialog close
    // -->

    public enum Action { SHOW, CLOSE }

    public static void autoExecute(ScriptEntry scriptEntry,
                                   @ArgName("action") Action action,
                                   @ArgName("script") @ArgLinear @ArgDefaultNull ScriptTag dialogScript,
                                   @ArgName("targets") @ArgPrefixed @ArgDefaultNull @ArgSubType(PlayerTag.class) List<PlayerTag> targets,
                                   @ArgName("per_player") boolean perPlayer) {
        if (targets == null) {
            if (!Utilities.entryHasPlayer(scriptEntry)) {
                throw new InvalidArgumentsRuntimeException("Must specify target player(s).");
            }
            targets = List.of(Utilities.getEntryPlayer(scriptEntry));
        }
        switch (action) {
            case SHOW -> {
                if (dialogScript == null) {
                    throw new InvalidArgumentsRuntimeException("Must specify a dialog script name for 'show'.");
                }
                if (!(dialogScript.getContainer() instanceof DialogScriptContainer container)) {
                    throw new InvalidArgumentsRuntimeException("Script '" + dialogScript.getName() + "' is not a dialog script container.");
                }
                Dialog dialog = null;
                BukkitTagContext context = (BukkitTagContext) scriptEntry.getContext();
                if (!perPlayer) {
                    dialog = container.buildDialog(context);
                    if (dialog == null) {
                        throw new InvalidArgumentsRuntimeException("Failed to build dialog from script '" + dialogScript.getName() + "'.");
                    }
                }
                for (PlayerTag playerTag : targets) {
                    if (!playerTag.isOnline()) {
                        Debug.echoError("Player '" + playerTag + "' is offline. Skipping...");
                        continue;
                    }
                    if (perPlayer) {
                        context.player = playerTag;
                        dialog = container.buildDialog(context);
                        if (dialog == null) {
                            Debug.echoError("Failed to build dialog from script '" + dialogScript.getName() + "' for player '" + playerTag + "'.");
                            continue;
                        }
                    }
                    playerTag.getPlayerEntity().showDialog(dialog);
                }
            }
            case CLOSE -> {
                for (PlayerTag playerTag : targets) {
                    if (!playerTag.isOnline()) {
                        Debug.echoError("Player '" + playerTag + "' is offline. Skipping...");
                        continue;
                    }
                    playerTag.getPlayerEntity().closeDialog();
                }
            }
        }
    }
}
