package com.schoolmanagement.common.storage;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Consumer;

/**
 * One-off: re-saves every photo and logo stored before uploads were cleaned
 * (Phase 16 review, finding 4), so their camera metadata goes too.
 *
 * <p>Off unless {@code app.storage.clean-existing-images} is true. Each school
 * is done in its own transaction, as that school; a file that cannot be read
 * is left as it is and logged, never failing the start-up.
 */
@Component
@ConditionalOnProperty(name = "app.storage.clean-existing-images", havingValue = "true")
class StoredImageCleanup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StoredImageCleanup.class);

    private final SchoolRepository schools;
    private final StudentRepository students;
    private final StaffRepository staff;
    private final FileStorage storage;
    private final StoredFiles storedFiles;
    private final TransactionTemplate transactions;

    StoredImageCleanup(SchoolRepository schools, StudentRepository students, StaffRepository staff,
                       FileStorage storage, StoredFiles storedFiles, TransactionTemplate transactions) {
        this.schools = schools;
        this.students = students;
        this.staff = staff;
        this.storage = storage;
        this.storedFiles = storedFiles;
        this.transactions = transactions;
    }

    @Override
    public void run(ApplicationArguments args) {
        int cleaned = 0;
        for (School school : schools.findAll()) {
            cleaned += TenantContext.runAs(school.getId(), () -> transactions.execute(status -> cleanSchool(school.getId())));
        }
        log.info("Stored image clean-up done: {} file(s) re-saved. Set app.storage.clean-existing-images back to false.",
                cleaned);
    }

    private int cleanSchool(Long schoolId) {
        int count = 0;
        for (Student student : students.findAllByPhotoUrlIsNotNull()) {
            count += clean(schoolId, student.getPhotoUrl(), "photos", ImagePreparer.Use.PHOTO, student::setPhotoUrl);
        }
        for (Staff member : staff.findAllByPhotoUrlIsNotNull()) {
            count += clean(schoolId, member.getPhotoUrl(), "staffphotos", ImagePreparer.Use.PHOTO, member::setPhotoUrl);
        }
        School school = schools.findById(schoolId).orElseThrow();
        if (school.getLogoUrl() != null) {
            count += clean(schoolId, school.getLogoUrl(), "logo", ImagePreparer.Use.LOGO, school::setLogoUrl);
        }
        return count;
    }

    private int clean(Long schoolId, String key, String folder, ImagePreparer.Use use, Consumer<String> setKey) {
        byte[] content = storage.read(schoolId, key).orElse(null);
        if (content == null) {
            return 0;
        }
        try {
            ImagePreparer.Prepared prepared = ImagePreparer.prepare(content, use, "image");
            String newKey = storage.store(schoolId, folder, prepared.type().extension(), prepared.content());
            setKey.accept(newKey);
            storedFiles.replaced(schoolId, newKey, key);
            return 1;
        } catch (BusinessRuleException unreadable) {
            log.warn("Left stored image {} as it is: {}", key, unreadable.getMessage());
            return 0;
        }
    }
}
