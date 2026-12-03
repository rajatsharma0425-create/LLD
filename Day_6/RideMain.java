import java.util.Objects;

public class RideMain {
    public static void main(String[] args) {
        DispatchService dispatch = new DispatchService();

        Driver ravi = new Driver("D1", new Vehicle(4));
        Ride small = new Ride("R1", 3);
        System.out.println(dispatch.assign(small, ravi));             // true
        System.out.println(ravi.getStatus() + " " + small.getStatus()); // ON_TRIP ACCEPTED

        Ride another = new Ride("R2", 2);
        System.out.println(dispatch.assign(another, ravi));           // false: Ravi is busy

        Driver meena = new Driver("D2", new Vehicle(4));
        Ride big = new Ride("R3", 6);
        System.out.println(dispatch.assign(big, meena));              // false: car too small
    }
}

enum DriverStatus { AVAILABLE, ON_TRIP }
enum RideStatus { REQUESTED, ACCEPTED }

class Vehicle {
    private final int capacity;
    Vehicle(int capacity) { this.capacity = capacity; }
    int getCapacity() { return capacity; }
}

class Driver {
    private final String id;
    private final Vehicle vehicle;
    private DriverStatus status = DriverStatus.AVAILABLE;
    Driver(String id, Vehicle vehicle) { this.id = id; this.vehicle = vehicle; }
    DriverStatus getStatus() { return status; }
    boolean checkAvailability(Ride ride){
        if(this.status!= DriverStatus.AVAILABLE || ride.getPassengerCount() > vehicle.getCapacity())return false;
        return true;

    }
    void onTrip(){
        if(this.status!= DriverStatus.AVAILABLE)throw new IllegalStateException("Driver"+id+" not available.");
        this.status=DriverStatus.ON_TRIP;
    }
    
}

class Ride {
    private final String id;
    private final int passengerCount;
    private Driver driver;
    private RideStatus status = RideStatus.REQUESTED;
    Ride(String id, int passengerCount) { this.id = id; this.passengerCount = passengerCount; }
    int getPassengerCount() { return passengerCount; }
    RideStatus getStatus() { return status; }
    void acceptBy(Driver driver){
        if(status!=RideStatus.REQUESTED)throw new IllegalStateException("Ride"+id+" already accepted.");
        this.driver = Objects.requireNonNull(driver);
        this.status = RideStatus.ACCEPTED;
    }
}

class DispatchService {
    boolean assign(Ride ride, Driver driver) {
        if(!driver.checkAvailability(ride))return false;
        driver.onTrip();
        ride.acceptBy(driver);
        return true;
    }
}