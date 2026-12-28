package q.frame7.mixin;

import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import q.frame7.SavedText;

@Mixin(Scoreboard.class)
public abstract class ScoreboardMixin {
    @Inject(
        method = {
            "onObjectiveAdded", "onObjectiveChanged", "onObjectiveRemoved", "onScoreChanged", "onPlayerRemoved", "onPlayerScoreRemoved",
            "onTeamAdded", "onTeamChanged", "onTeamRemoved", "setDisplayObjective", "removePlayerFromTeam(Ljava/lang/String;Lnet/minecraft/world/scores/PlayerTeam;)V"
        },
        at = @At("HEAD")
    )
    private void frame7$changed(CallbackInfo ci) {
        SavedText.namesChanged();
    }

    @Inject(method = "addPlayerToTeam", at = @At("HEAD"))
    private void frame7$joined(CallbackInfoReturnable<Boolean> cir) {
        SavedText.namesChanged();
    }
}
