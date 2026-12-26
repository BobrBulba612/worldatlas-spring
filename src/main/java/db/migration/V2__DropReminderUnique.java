package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Раньше у человека могла быть только одна напоминалка: на chat_id стояло ограничение уникальности.
 * Имя ограничения Hibernate придумывал сам, поэтому ищем его, а не пишем в SQL.
 */
public class V2__DropReminderUnique extends BaseJavaMigration {
    static final String FIND =
        "select tc.constraint_name from information_schema.table_constraints tc " +
        "join information_schema.constraint_column_usage ccu " +
        "on ccu.constraint_name = tc.constraint_name and ccu.table_schema = tc.table_schema " +
        "where tc.constraint_type = 'UNIQUE' and lower(tc.table_name) = 'reminders' " +
        "and lower(ccu.column_name) = 'chat_id'";

    @Override
    public void migrate(Context context) throws Exception {
        try (Statement statement = context.getConnection().createStatement()) {
            List<String> names = new ArrayList<>();
            try (ResultSet found = statement.executeQuery(FIND)) {
                while (found.next()) names.add(found.getString(1));
            }
            for (String name : names) {
                statement.execute("alter table reminders drop constraint \"" + name + "\"");
            }
        }
    }
}
