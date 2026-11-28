package local.rbk;

import java.io.IOException;
import java.util.List;

/**
 * Somewhere cards come from. To add one, implement this and point {@link MainActivity#source} at it
 * (or add a picker once there are several). {@link #fetch} runs on a background thread and may only
 * use the network through the given Http.
 */
interface CardSource {
    /** Shown in the app and stored with each card, e.g. the website name. */
    String name();

    List<Card> fetch(Net.Http http) throws IOException;
}
