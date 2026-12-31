package tn.esprit.learnhub.marketplace.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;

/**
 * Migration douce des bases MySQL déjà créées : Hibernate avait créé orders.status en ENUM('FAILED','PAID',...).
 * Le nouveau statut EXPIRED n'y entrerait pas, et ddl-auto=update ne modifie jamais une colonne existante.
 * On la passe donc une seule fois en VARCHAR(20) (idempotent, sans effet sur H2 ni sur une base neuve).
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class MySqlEnumColumnPatcher implements ApplicationRunner {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            if (!connection.getMetaData().getDatabaseProductName().toLowerCase().contains("mysql")) {
                return;
            }
        }
        List<String> types = jdbcTemplate.queryForList("""
                select COLUMN_TYPE from information_schema.COLUMNS
                where TABLE_SCHEMA = database() and TABLE_NAME = 'orders' and COLUMN_NAME = 'status'
                """, String.class);
        if (!types.isEmpty() && types.get(0).toLowerCase().startsWith("enum")) {
            jdbcTemplate.execute("alter table orders modify column status varchar(20) not null");
            log.info("Colonne orders.status migrée de {} vers VARCHAR(20) (statut EXPIRED)", types.get(0));
        }
    }
}
