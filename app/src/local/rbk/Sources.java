package local.rbk;

import java.util.Arrays;
import java.util.List;

/** All card sources the app knows. Add new ones here. */
final class Sources {
    private Sources() {}

    static final String DEFAULT = RandomBonuskaart.ID;

    static final List<CardSource> ALL = Arrays.asList(new RandomBonuskaart());

    static CardSource byId(String id) {
        for (CardSource s : ALL) if (s.id().equals(id)) return s;
        return ALL.get(0);
    }
}
