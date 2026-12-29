package com.pict.gatesecurity.loader;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Legacy authorized_students.json loader retired.
 * All On-roll FE to Phd Students list 2026-27.xlsx (loaded by StudentExcelDataLoader)
 * is the authoritative institutional student database.
 */
@Component
@Order(13)
@Slf4j
public class StudentDataLoader implements CommandLineRunner {

    @Override
    public void run(String... args) {
        log.info("StudentDataLoader: Legacy TE E&TCE JSON seeding disabled; using 2026-27 All On-roll student Excel.");
    }
}
