package com.kovan.shop.identity.application;

import com.kovan.shop.common.domain.DomainException;
import com.kovan.shop.common.domain.ErrorCodes;
import com.kovan.shop.identity.domain.District;
import com.kovan.shop.identity.infrastructure.CityRepository;
import com.kovan.shop.identity.infrastructure.DistrictRepository;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Provinces and districts for the address form (spec §6, acceptance criterion 33), in Turkish alphabetical order
 * (Çankırı after Bursa, İstanbul after Iğdır). The data is fixed (migration V4), so it is read once, on first use, and
 * kept in memory as immutable lists: the public endpoints cost no database work afterwards. A new migration that
 * changes the data takes effect on restart.
 */
@Service
public class LocationService {

    private static final Locale TURKISH = Locale.forLanguageTag("tr");

    private final CityRepository cities;
    private final DistrictRepository districts;
    private final TransactionTemplate transaction;

    private volatile Locations loaded;

    LocationService(CityRepository cities, DistrictRepository districts, TransactionTemplate transaction) {
        this.cities = cities;
        this.districts = districts;
        this.transaction = transaction;
    }

    public List<Place> cities() {
        return locations().cities();
    }

    /** An unknown province fails with 404 RESOURCE_NOT_FOUND. */
    public List<Place> districts(int cityId) {
        List<Place> found = locations().districtsByCity().get(cityId);
        if (found == null) {
            throw new DomainException(ErrorCodes.RESOURCE_NOT_FOUND, HttpStatus.NOT_FOUND);
        }
        return found;
    }

    private Locations locations() {
        Locations current = loaded;
        if (current == null) {
            synchronized (this) {
                current = loaded;
                if (current == null) {
                    current = transaction.execute(status -> load());
                    loaded = current;
                }
            }
        }
        return current;
    }

    private Locations load() {
        List<Place> allCities = sorted(cities.findAll().stream()
                .map(city -> new Place(city.getId(), city.getName()))
                .toList());
        Map<Integer, List<District>> byCity = districts.findAllWithCity().stream()
                .collect(Collectors.groupingBy(d -> (int) d.getCity().getId()));
        Map<Integer, List<Place>> districtsByCity = allCities.stream()
                .collect(Collectors.toUnmodifiableMap(
                        Place::id,
                        city -> sorted(byCity.getOrDefault(city.id(), List.of()).stream()
                                .map(d -> new Place(d.getId(), d.getName()))
                                .toList())));
        return new Locations(allCities, districtsByCity);
    }

    private static List<Place> sorted(List<Place> places) {
        // Collator is not thread-safe: one per call.
        Collator collator = Collator.getInstance(TURKISH);
        return places.stream()
                .sorted(Comparator.comparing(Place::name, collator))
                .toList();
    }

    private record Locations(List<Place> cities, Map<Integer, List<Place>> districtsByCity) {}
}
