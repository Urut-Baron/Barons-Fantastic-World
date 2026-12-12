package com.baronwu.fantasticworld;

import java.util.List;
import java.util.Set;

/** One registry per Rapier scene. Null denotes the fixed world, not a missing edge. */
public interface ShipLinks {
    record Joint(Object a, Object b, Object handle) {}
    List<Joint> bfw$joints();

    interface Rope {
        boolean bfw$attached(Set<Object> bodies);
    }
}
