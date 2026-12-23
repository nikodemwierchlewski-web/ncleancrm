package pl.nclean.crm.work;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.shared.removal.JdbcRemovalHandler;
import pl.nclean.crm.shared.removal.RemovalCommand;

@Component
public class BookingRemovalHandler extends JdbcRemovalHandler {
    private final CrmRecords records;

    public BookingRemovalHandler(JdbcTemplate db, CrmRecords records) {
        super(db, "booking", "booking", Guard.WORK, Marker.TIMESTAMP);
        this.records = records;
    }

    @Override
    protected void validate(RemovalCommand command, Map<String, Object> row) {
        if (command.restore()) return;
        if (row.get("timer_started") != null) {
            throw new IllegalArgumentException("Najpierw zatrzymaj pomiar czasu tego zlecenia.");
        }
    }

    @Override
    protected void perform(RemovalCommand command, Map<String, Object> row) {
        super.perform(command, row);
        if (command.restore()) records.checkRestored(command.id());
    }

    @Override
    protected String day(Map<String, Object> row) { return row.get("day").toString(); }
}
