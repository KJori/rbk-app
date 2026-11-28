package local.rbk;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The cached cards, the ones the user removed, and which one is on screen. Works fully offline. */
final class CardStore {
    /** More than any source offers today; keeps the stored list small. */
    static final int MAX = 50;

    private final Prefs p;
    private final Random random;

    CardStore(Prefs p, Random random) {
        this.p = p;
        this.random = random;
    }

    List<Card> cards() { return Card.parseAll(p.cards()); }

    List<Card> removed() { return Card.parseAll(p.removed()); }

    /** The card on screen, or null when the cache is empty. */
    Card current() {
        List<Card> all = cards();
        String k = p.currentKey();
        for (Card c : all) if (c.key().equals(k)) return c;
        return all.isEmpty() ? null : all.get(0);
    }

    /** Shows a random cached card, a different one than now when there is more than one. */
    Card pickRandom() {
        List<Card> all = cards();
        if (all.isEmpty()) {
            p.setCurrentKey("");
            return null;
        }
        Card now = current();
        List<Card> others = new ArrayList<>();
        for (Card c : all) if (now == null || !c.key().equals(now.key())) others.add(c);
        List<Card> from = others.isEmpty() ? all : others;
        Card c = from.get(random.nextInt(from.size()));
        p.setCurrentKey(c.key());
        return c;
    }

    /** "Remove this card": the current card leaves the cache (and is not re-added by a refill) and another one shows. */
    Card removeCurrent() {
        Card now = current();
        if (now == null) return null;
        List<Card> all = cards();
        all.removeIf(c -> c.key().equals(now.key()));
        p.setCards(Card.serialize(all));
        List<Card> gone = removed();
        gone.removeIf(c -> c.key().equals(now.key()));
        gone.add(now);
        p.setRemoved(Card.serialize(gone));
        p.setCurrentKey("");
        return pickRandom();
    }

    /** Puts every removed card back in the cache. */
    void restoreRemoved() {
        List<Card> all = cards();
        for (Card c : removed()) if (!contains(all, c)) all.add(c);
        p.setRemoved("");
        p.setCards(Card.serialize(trim(all)));
    }

    /** Adds fetched cards that are not cached or removed yet. Returns how many were new. */
    int merge(List<Card> fetched) {
        List<Card> all = cards();
        List<Card> gone = removed();
        int added = 0;
        for (Card c : fetched) {
            if (contains(all, c) || contains(gone, c)) continue;
            all.add(c);
            added++;
        }
        p.setCards(Card.serialize(trim(all)));
        return added;
    }

    private static boolean contains(List<Card> list, Card c) {
        for (Card o : list) if (o.key().equals(c.key())) return true;
        return false;
    }

    /** Keeps the newest {@link #MAX}. */
    private static List<Card> trim(List<Card> all) {
        return all.size() <= MAX ? all : new ArrayList<>(all.subList(all.size() - MAX, all.size()));
    }
}
