package local.rbk;

import java.util.List;
import java.util.Random;

/** The cached cards and which one is on screen. Works fully offline. */
final class CardStore {
    private final Prefs p;
    private final Random random;

    CardStore(Prefs p, Random random) {
        this.p = p;
        this.random = random;
    }

    List<Card> cards() { return Card.parseAll(p.cards()); }

    /** The card on screen, or null when the cache is empty. */
    Card current() {
        List<Card> all = cards();
        for (Card c : all) if (c.digits.equals(p.current())) return c;
        return all.isEmpty() ? null : all.get(0);
    }

    /** Shows a random cached card, a different one than now when there is more than one. */
    Card pickRandom() {
        List<Card> all = cards();
        Card now = current();
        if (all.size() > 1) all.removeIf(c -> c.digits.equals(now.digits));
        Card next = all.isEmpty() ? null : all.get(random.nextInt(all.size()));
        p.setCurrent(next == null ? "" : next.digits);
        return next;
    }

    /** "Remove this card": drops the card on screen and shows another. "Get cards" brings it back. */
    Card removeCurrent() {
        Card now = current();
        if (now == null) return null;
        List<Card> all = cards();
        all.removeIf(c -> c.digits.equals(now.digits));
        p.setCards(Card.serialize(all));
        p.setCurrent("");
        return pickRandom();
    }

    /** Adds fetched cards that are not cached yet. Returns how many were new. */
    int merge(List<Card> fetched) {
        List<Card> all = cards();
        int added = 0;
        for (Card c : fetched) {
            boolean known = false;
            for (Card o : all) known |= o.digits.equals(c.digits);
            if (!known) {
                all.add(c);
                added++;
            }
        }
        p.setCards(Card.serialize(all));
        return added;
    }
}
