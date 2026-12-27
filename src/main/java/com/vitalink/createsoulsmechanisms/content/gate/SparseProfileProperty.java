package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.level.block.state.properties.Property;

/** Public Property API: Masters serialize only profile slots which can own offset zero. */
public final class SparseProfileProperty extends Property<Integer> {
    private final List<Integer> values;
    public SparseProfileProperty(String name,Collection<Integer> values) {
        super(name,Integer.class);
        this.values=values.stream().distinct().sorted().toList();
        if(this.values.size()<2||this.values.getFirst()<0) throw new IllegalArgumentException("Invalid sparse profile domain");
    }
    @Override public Collection<Integer> getPossibleValues() { return values; }
    @Override public String getName(Integer value) { return value.toString(); }
    @Override public Optional<Integer> getValue(String value) {
        try {
            int parsed=Integer.parseInt(value);
            return values.contains(parsed)?Optional.of(parsed):Optional.empty();
        } catch(NumberFormatException ignored) { return Optional.empty(); }
    }
    @Override public boolean equals(Object other) {
        return this==other||other instanceof SparseProfileProperty property&&super.equals(other)&&values.equals(property.values);
    }
    @Override public int generateHashCode() { return 31*super.generateHashCode()+values.hashCode(); }
}
