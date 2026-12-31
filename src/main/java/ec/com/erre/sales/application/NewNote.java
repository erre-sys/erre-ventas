package ec.com.erre.sales.application;

import ec.com.erre.sales.domain.Note;
import java.util.UUID;

/** What a person provides to create a note. */
public record NewNote(String title, String body) {

    Note toNote(UUID id) {
        return new Note(id, title, body);
    }
}
