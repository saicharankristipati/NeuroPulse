package com.lastmile.seed;

import com.lastmile.domain.Patient;
import com.lastmile.repository.PatientRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@Profile("dev")
public class SeedRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedRunner.class);

    private final PatientRepository patientRepository;

    public SeedRunner(PatientRepository patientRepository) {
        this.patientRepository = patientRepository;
    }

    @Override
    public void run(String... args) {
        if (patientRepository.count() > 0) {
            log.info("Seed skipped — patients table is not empty");
            return;
        }

        patientRepository.save(Patient.builder()
                .name("John Test")
                .phoneNumber("whatsapp:+15551230001")
                .caregiverPhone("+15557770001")
                .dischargeDate(LocalDate.now().minusDays(2))
                .build());

        patientRepository.save(Patient.builder()
                .name("Sarah Demo")
                .phoneNumber("whatsapp:+15551230002")
                .caregiverPhone("+15557770002")
                .dischargeDate(LocalDate.now().minusDays(5))
                .build());

        log.info("Seeded 2 demo patients (John Test, Sarah Demo)");
    }
}
