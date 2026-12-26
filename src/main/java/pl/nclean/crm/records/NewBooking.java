package pl.nclean.crm.records;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

/** A visit as the owner typed it in or as an accepted online request describes it. Nothing is checked yet. */
public record NewBooking(
        UUID token,
        LocalDate day,
        LocalTime starts,
        Long customer,
        String name,
        String phone,
        String address,
        Map<Long, BigDecimal> quantities,
        Map<Long, BigDecimal> prices,
        Map<Long, ChemistryService.Forecast> forecasts,
        String source,
        String referral,
        String note,
        boolean historical,
        CustomerType.Choice type,
        String historicalTotal,
        Long routeDistrict) {
    /** An ordinary planned visit, without the fields used only for past jobs and for the calendar of districts. */
    public NewBooking(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String phone,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts,
            String source,
            String referral,
            String note) {
        this(
                token,
                day,
                starts,
                customer,
                name,
                phone,
                address,
                quantities,
                prices,
                forecasts,
                source,
                referral,
                note,
                false,
                null,
                null,
                null);
    }
}
