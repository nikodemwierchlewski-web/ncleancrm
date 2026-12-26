package pl.nclean.crm.support;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import pl.nclean.crm.records.ChemistryService;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.records.CustomerType;
import pl.nclean.crm.records.NewBooking;
import pl.nclean.crm.work.WorkService;

/** Books and completes visits in tests, with the fields a test does not care about left out. */
public final class Visits {
    private Visits() {}

    public static long book(
            CrmRecords records,
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String phone,
            String address,
            Map<Long, BigDecimal> quantities) {
        return records.book(new NewBooking(
                token,
                day,
                starts,
                customer,
                name,
                phone,
                address,
                quantities,
                Map.of(),
                Map.of(),
                "UNKNOWN",
                "",
                "",
                false,
                null,
                null,
                null));
    }

    public static long book(
            CrmRecords records,
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String phone,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts) {
        return records.book(new NewBooking(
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
                "UNKNOWN",
                "",
                "",
                false,
                null,
                null,
                null));
    }

    public static long book(
            CrmRecords records,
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
        return records.book(new NewBooking(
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
                null));
    }

    public static long book(
            CrmRecords records,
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
            boolean historical) {
        return records.book(new NewBooking(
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
                historical,
                null,
                null,
                null));
    }

    public static long book(
            CrmRecords records,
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
            CustomerType.Choice type) {
        return records.book(new NewBooking(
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
                historical,
                type,
                null,
                null));
    }

    public static long book(
            CrmRecords records,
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
            String historicalTotal) {
        return records.book(new NewBooking(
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
                historical,
                type,
                historicalTotal,
                null));
    }

    public static long book(
            CrmRecords records,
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
        return records.book(new NewBooking(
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
                historical,
                type,
                historicalTotal,
                routeDistrict));
    }

    public static void complete(
            WorkService work,
            long id,
            long version,
            String price,
            String minutes,
            String note,
            Map<Integer, BigDecimal> prices,
            Map<Integer, Integer> times,
            List<WorkService.Measurement> measured,
            String actor) {
        work.complete(new WorkService.Completion(id, version, price, minutes, note, prices, times, measured), actor);
    }
}
