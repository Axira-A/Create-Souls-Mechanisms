package com.vitalink.createsoulsmechanisms.mechanism.binding;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import com.mojang.serialization.Codec;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismCommand;

public record LeverBindings(List<BoundMechanismTarget> targets) {
    public static final int MAX_TARGETS = 64;
    public static final LeverBindings EMPTY = new LeverBindings(List.of());
    public static final Codec<LeverBindings> CODEC = BoundMechanismTarget.CODEC.listOf(0, MAX_TARGETS)
        .xmap(LeverBindings::new, LeverBindings::targets);

    public LeverBindings {
        var unique = new ArrayList<BoundMechanismTarget>();
        for (var target : targets) if (unique.stream().noneMatch(target::sameIdentity)) unique.add(target);
        targets = List.copyOf(unique);
        if (targets.size() > MAX_TARGETS) throw new IllegalArgumentException("Too many bound mechanisms");
    }

    public LeverBindings with(BoundMechanismTarget target) {
        if (targets.stream().anyMatch(target::sameIdentity)
            || targets.size() >= MAX_TARGETS) return this;
        var result = new ArrayList<>(targets);
        result.add(target);
        return new LeverBindings(result);
    }
    public LeverBindings toggle(BoundMechanismTarget target) {
        if (targets.stream().noneMatch(target::sameIdentity)) return with(target);
        return new LeverBindings(targets.stream().filter(existing -> !existing.sameIdentity(target)).toList());
    }
    public LeverBindings withCommands(Map<BoundMechanismTarget.Identity, MechanismCommand> commands) {
        for (var entry : commands.entrySet()) {
            var existing = targets.stream().filter(target -> target.identity().equals(entry.getKey())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Cannot configure an unbound identity"));
            if (entry.getValue() == null || entry.getValue() == MechanismCommand.LEGACY_TOGGLE && existing.command().directional())
                throw new IllegalArgumentException("Cannot restore a directional binding to legacy toggle");
        }
        return new LeverBindings(targets.stream().map(target -> target.withCommand(commands.getOrDefault(target.identity(), target.command()))).toList());
    }
}
