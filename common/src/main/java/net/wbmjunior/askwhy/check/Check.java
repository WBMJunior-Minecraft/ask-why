package net.wbmjunior.askwhy.check;

import net.minecraft.server.level.ServerPlayer;
import net.wbmjunior.askwhy.answer.Answer;
import org.jspecify.annotations.Nullable;

/** One subject Ask Why can explain. */
public interface Check {
    /** The settings name, for example "bed". */
    String subject();

    /** The answer, or null if the target isn't something this check explains. */
    @Nullable Answer explain(ServerPlayer asker, Target target);
}
