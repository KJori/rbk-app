package local.rbk;

import java.io.IOException;
import java.util.List;

/**
 * Somewhere cards come from. To add one: implement this, and list it in {@link Sources#ALL}.
 * {@link #fetch} runs on a background thread and may only use the network through the given Http.
 */
interface CardSource {
    /** Stable id, stored with each card. Never change it once released. */
    String id();

    /** Shown in the app, e.g. the website name. */
    String name();

    /** One line about what it offers. */
    String about();

    List<Card> fetch(Net.Http http) throws IOException;
}
