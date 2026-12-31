package ec.com.erre.sales.domain.port;

import ec.com.erre.sales.domain.Note;
import java.util.Optional;
import java.util.UUID;

/** What the domain needs to store and read notes. Implemented by the infrastructure. */
public interface NoteRepository {

    /** The newest notes first. */
    ResultPage<Note> findPage(int page, int size);

    Optional<Note> findById(UUID id);

    Note save(Note note);
}
