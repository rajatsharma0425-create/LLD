package Day_7;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class Main {
    public static void main(String[] args) {
        // ---------- Setup (the composition root) ----------
        Branch blr = new Branch("BLR-1", "Bengaluru");
        blr.addCar(new Car("C1", "KA01AB1111", CarType.SEDAN, 250_000));   // Rs 2,500/day
        blr.addCar(new Car("C2", "KA01AB2222", CarType.SEDAN, 280_000));   // Rs 2,800/day
        blr.addCar(new Car("C3", "KA01AB3333", CarType.SUV, 400_000));     // Rs 4,000/day

        RentalService rentals = new RentalService(
                List.of(blr), new InMemoryReservationRepository(), new WeeklyDiscountPricing(7, 10));
        Customer asha = new Customer("U1", "Asha", "DL-0420110012345");

        // ---------- FR1: search ----------
        DateRange dec10to13 = new DateRange(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 13));
        System.out.println("Sedans Dec 10-13: " + ids(rentals.findAvailable("BLR-1", CarType.SEDAN, dec10to13)));

        // ---------- FR2: reserve ----------
        Reservation r1 = rentals.reserve(asha, "BLR-1", "C1", dec10to13);
        System.out.println("Booked " + r1.id() + " for " + r1.priceInPaise() + " paise");

        DateRange dec12to15 = new DateRange(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 15));
        System.out.println("Sedans Dec 12-15: " + ids(rentals.findAvailable("BLR-1", CarType.SEDAN, dec12to15)));

        try {
            rentals.reserve(asha, "BLR-1", "C1", dec12to15);                // overlaps r1
        } catch (CarNotAvailableException e) {
            System.out.println("Rejected: " + e.getMessage());
        }

        // ---------- FR3: pricing rule (8 days, so 10% weekly discount) ----------
        DateRange dec20to28 = new DateRange(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 28));
        Reservation r2 = rentals.reserve(asha, "BLR-1", "C3", dec20to28);
        System.out.println("Booked " + r2.id() + " for " + r2.priceInPaise() + " paise");

        // ---------- FR4: cancel frees the car ----------
        rentals.cancel(r1.id());
        System.out.println("After cancel, sedans Dec 12-15: " + ids(rentals.findAvailable("BLR-1", CarType.SEDAN, dec12to15)));
    }

    static List<String> ids(List<Car> cars) {
        List<String> result = new ArrayList<>();
        for (Car c : cars) result.add(c.id());
        return result;
    }
}

// ========== Step 1 → enums and value objects ==========
enum CarType { HATCHBACK, SEDAN, SUV }
enum ReservationStatus { CONFIRMED, CANCELLED }

// Value object: the overlap rule lives with the data it uses
record DateRange(LocalDate start, LocalDate endExclusive) {
    DateRange {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(endExclusive, "endExclusive");
        if (!start.isBefore(endExclusive)) throw new IllegalArgumentException("start must be before end");
    }
    boolean overlaps(DateRange other) {
        return start.isBefore(other.endExclusive) && other.start.isBefore(endExclusive);
    }
    long days() { return ChronoUnit.DAYS.between(start, endExclusive); }
}

// ========== Step 2 → entities ==========
final class Car {
    private final String id;
    private final String licensePlate;
    private final CarType type;
    private final long dailyRateInPaise;

    Car(String id, String licensePlate, CarType type, long dailyRateInPaise) {
        if (dailyRateInPaise <= 0) throw new IllegalArgumentException("rate must be positive");
        this.id = Objects.requireNonNull(id);
        this.licensePlate = Objects.requireNonNull(licensePlate);
        this.type = Objects.requireNonNull(type);
        this.dailyRateInPaise = dailyRateInPaise;
    }
    String id() { return id; }
    CarType type() { return type; }
    long dailyRateInPaise() { return dailyRateInPaise; }
}

// Aggregation: a Branch HOLDS cars that exist on their own (a car can move to another branch)
final class Branch {
    private final String id;
    private final String city;
    private final Map<String, Car> carsById = new HashMap<>();

    Branch(String id, String city) { this.id = Objects.requireNonNull(id); this.city = Objects.requireNonNull(city); }
    void addCar(Car car) {
        if (carsById.putIfAbsent(car.id(), car) != null) throw new IllegalArgumentException("duplicate car " + car.id());
    }
    Optional<Car> findCar(String carId) { return Optional.ofNullable(carsById.get(carId)); }
    List<Car> carsOfType(CarType type) {
        List<Car> result = new ArrayList<>();
        for (Car c : carsById.values()) if (c.type() == type) result.add(c);
        result.sort((a, b) -> a.id().compareTo(b.id()));      // stable order for display
        return result;
    }
    String id() { return id; }
}

record Customer(String id, String name, String drivingLicenseNumber) {
    Customer {
        Objects.requireNonNull(id);
        if (drivingLicenseNumber == null || drivingLicenseNumber.isBlank())
            throw new IllegalArgumentException("a driving license is required to rent");
    }
}

final class Reservation {
    private final String id;
    private final Customer customer;
    private final Car car;                       // association: the reservation REFERS to a car
    private final DateRange period;
    private final long priceInPaise;
    private ReservationStatus status = ReservationStatus.CONFIRMED;

    Reservation(String id, Customer customer, Car car, DateRange period, long priceInPaise) {
        this.id = id; this.customer = customer; this.car = car; this.period = period; this.priceInPaise = priceInPaise;
    }

    // Tell, don't ask: the reservation answers "do you block this car for this period?"
    boolean blocks(DateRange requested) {
        return status == ReservationStatus.CONFIRMED && period.overlaps(requested);
    }
    void cancel() {
        if (status == ReservationStatus.CANCELLED) throw new IllegalStateException("already cancelled: " + id);
        status = ReservationStatus.CANCELLED;
    }
    String id() { return id; }
    Car car() { return car; }
    long priceInPaise() { return priceInPaise; }
}

final class CarNotAvailableException extends RuntimeException {
    CarNotAvailableException(String carId, DateRange period) {
        super("car " + carId + " is not available from " + period.start() + " to " + period.endExclusive());
    }
}

// ========== Step 4 → interfaces only where things vary ==========
interface PricingStrategy { long priceFor(Car car, DateRange period); }

final class WeeklyDiscountPricing implements PricingStrategy {
    private final int minDaysForDiscount;
    private final int discountPercent;
    WeeklyDiscountPricing(int minDaysForDiscount, int discountPercent) {
        this.minDaysForDiscount = minDaysForDiscount;
        this.discountPercent = discountPercent;
    }
    @Override public long priceFor(Car car, DateRange period) {
        long gross = Math.multiplyExact(car.dailyRateInPaise(), period.days());
        return period.days() >= minDaysForDiscount ? gross - gross * discountPercent / 100 : gross;
    }
}

interface ReservationRepository {
    void save(Reservation reservation);
    Optional<Reservation> findById(String id);
    List<Reservation> findByCar(String carId);
}

final class InMemoryReservationRepository implements ReservationRepository {
    private final Map<String, Reservation> byId = new HashMap<>();
    @Override public void save(Reservation r) { byId.put(r.id(), r); }
    @Override public Optional<Reservation> findById(String id) { return Optional.ofNullable(byId.get(id)); }
    @Override public List<Reservation> findByCar(String carId) {
        List<Reservation> result = new ArrayList<>();
        for (Reservation r : byId.values()) if (r.car().id().equals(carId)) result.add(r);
        return result;
    }
}

// ========== Step 5 → the service: orchestrates, holds no business rules of its own ==========
final class RentalService {
    private final Map<String, Branch> branchesById = new HashMap<>();
    private final ReservationRepository reservations;
    private final PricingStrategy pricing;
    private int nextReservationNumber = 1;

    RentalService(List<Branch> branches, ReservationRepository reservations, PricingStrategy pricing) {
        for (Branch b : branches) branchesById.put(b.id(), b);
        this.reservations = Objects.requireNonNull(reservations);
        this.pricing = Objects.requireNonNull(pricing);
    }

    List<Car> findAvailable(String branchId, CarType type, DateRange period) {
        List<Car> result = new ArrayList<>();
        for (Car car : branch(branchId).carsOfType(type)) if (isFree(car, period)) result.add(car);
        return result;
    }

    Reservation reserve(Customer customer, String branchId, String carId, DateRange period) {
        Objects.requireNonNull(customer, "customer");
        Car car = branch(branchId).findCar(carId)
                .orElseThrow(() -> new IllegalArgumentException("no car " + carId + " at " + branchId));
        if (!isFree(car, period)) throw new CarNotAvailableException(carId, period);   // check first...
        Reservation r = new Reservation("RES-" + nextReservationNumber++, customer, car, period,
                pricing.priceFor(car, period));
        reservations.save(r);                                                           // ...then change state
        return r;
    }

    void cancel(String reservationId) {
        reservations.findById(reservationId)
                .orElseThrow(() -> new IllegalArgumentException("no reservation " + reservationId))
                .cancel();
    }

    private boolean isFree(Car car, DateRange period) {
        for (Reservation r : reservations.findByCar(car.id())) if (r.blocks(period)) return false;
        return true;
    }

    private Branch branch(String branchId) {
        Branch b = branchesById.get(branchId);
        if (b == null) throw new IllegalArgumentException("no branch " + branchId);
        return b;
    }
}