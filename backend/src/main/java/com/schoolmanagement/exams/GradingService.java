package com.schoolmanagement.exams;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.dto.GradeBandRequest;
import com.schoolmanagement.exams.dto.GradeBandResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Grade bands, and turning a percentage into a grade (EXM-6).
 *
 * <p>Per school, because grading scales are not universal: an A might start at
 * 80 in one school and 90 in another. A hardcoded scale would be wrong for
 * most customers on day one.
 *
 * <p>Bands are validated as <strong>non-overlapping</strong> on save. Without
 * that, two bands could both claim 85% and which grade a child received would
 * depend on row order -- the sort of bug that surfaces on a printed report
 * card in front of a parent.
 */
@Service
public class GradingService {

    private final GradeBandRepository bandRepository;

    public GradingService(GradeBandRepository bandRepository) {
        this.bandRepository = bandRepository;
    }

    @Transactional(readOnly = true)
    public List<GradeBandResponse> list() {
        return bandRepository.findAllByOrderByMinPercentageDesc().stream()
                .map(GradingService::toResponse)
                .toList();
    }

    @Transactional
    public GradeBandResponse create(GradeBandRequest request) {
        String grade = request.grade().toUpperCase(Locale.ROOT).trim();

        bandRepository.findByGrade(grade).ifPresent(existing -> {
            throw DuplicateResourceException.of("Grade", "code", grade);
        });

        GradeBand band = new GradeBand(grade, request.minPercentage(), request.maxPercentage());
        apply(band, request);

        validateRange(band);
        rejectOverlap(band, null);

        return toResponse(bandRepository.save(band));
    }

    @Transactional
    public GradeBandResponse update(UUID id, GradeBandRequest request) {
        GradeBand band = find(id);
        String grade = request.grade().toUpperCase(Locale.ROOT).trim();

        bandRepository.findByGrade(grade)
                .filter(other -> !other.getId().equals(band.getId()))
                .ifPresent(other -> {
                    throw DuplicateResourceException.of("Grade", "code", grade);
                });

        band.setGrade(grade);
        band.setMinPercentage(request.minPercentage());
        band.setMaxPercentage(request.maxPercentage());
        apply(band, request);

        validateRange(band);
        rejectOverlap(band, band.getId());

        return toResponse(bandRepository.save(band));
    }

    @Transactional
    public void delete(UUID id) {
        // Hard delete: a band is configuration, not a record. Results already
        // shown keep their grade because the grade is resolved and returned at
        // read time from whatever bands exist -- see the note in
        // ResultService about why nothing is stored.
        bandRepository.delete(find(id));
    }

    /**
     * The grade for a percentage, or empty when the school has no matching band.
     *
     * <p>Returns empty rather than inventing a grade. A school that has not
     * configured bands should see no grade at all, not a fabricated "N/A" that
     * looks like a real result.
     */
    public Optional<GradeBand> gradeFor(List<GradeBand> bands, BigDecimal percentage) {
        return bands.stream()
                .filter(band -> band.contains(percentage))
                .findFirst();
    }

    /** All bands, top down, for callers resolving many percentages at once. */
    public List<GradeBand> allBands() {
        return bandRepository.findAllByOrderByMinPercentageDesc();
    }

    private void apply(GradeBand band, GradeBandRequest request) {
        band.setGradePoint(request.gradePoint());
        band.setRemarks(request.remarks());
        band.setPassing(request.passing());
    }

    private void validateRange(GradeBand band) {
        if (band.getMaxPercentage().compareTo(band.getMinPercentage()) < 0) {
            throw new BusinessRuleException(
                    "The maximum percentage cannot be below the minimum");
        }
    }

    /**
     * Refuses a band that overlaps an existing one.
     *
     * <p>Overlapping bands make the grade for a percentage depend on which row
     * happens to be read first, which is not something a school should ever
     * have to debug from a report card.
     */
    private void rejectOverlap(GradeBand candidate, Long ignoreId) {
        bandRepository.findAllByOrderByMinPercentageDesc().stream()
                .filter(existing -> ignoreId == null || !existing.getId().equals(ignoreId))
                .filter(existing -> existing.overlaps(candidate))
                .findFirst()
                .ifPresent(clash -> {
                    throw new BusinessRuleException(
                            "This range overlaps grade %s (%s-%s%%)".formatted(
                                    clash.getGrade(),
                                    clash.getMinPercentage().toPlainString(),
                                    clash.getMaxPercentage().toPlainString()));
                });
    }

    private GradeBand find(UUID id) {
        return bandRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Grade band", id));
    }

    static GradeBandResponse toResponse(GradeBand band) {
        return new GradeBandResponse(
                band.getUuid(), band.getGrade(),
                band.getMinPercentage().toPlainString(),
                band.getMaxPercentage().toPlainString(),
                band.getGradePoint() == null ? null : band.getGradePoint().toPlainString(),
                band.getRemarks(), band.isPassing());
    }
}
