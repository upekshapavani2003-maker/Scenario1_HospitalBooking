package hospitalbooking;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;


public class NewBookingSystem {

    // Minimum and maximum delay for each external service
    private static final int MIN_DELAY_MS = 200;
    private static final int MAX_DELAY_MS = 2000;

    // Each external service call has a 3% chance of failure
    private static final double SERVICE_FAILURE_PROBABILITY = 0.03;

    // Controls whether individual booking results are printed
    private static final boolean PRINT_INDIVIDUAL_RESULTS = true;

    // Custom exception representing an external service failure
    private static class ServiceException extends Exception {

        private static final long serialVersionUID = 1L;

        public ServiceException(String message) {
            super(message);
        }
    }

    // Shared statistics object
    private final BookingStats stats;

    // Constructor
    public NewBookingSystem(BookingStats stats) {
        this.stats = stats;
    }

    /**
     * Processes all patient bookings concurrently.
     *
     * A separate virtual thread is created for each booking.
     * The method waits until all submitted tasks finish.
     */
    public void processAllBookings(int numberOfPatients) {

        System.out.println(
                "Processing " + numberOfPatients +
                        " booking requests concurrently..."
        );

        // Start measuring the total execution time
        stats.startTimer();

        // Create an executor that creates one virtual thread per task
        ExecutorService executor =
                Executors.newVirtualThreadPerTaskExecutor();

        try {

            // Submit all patient booking tasks
            for (int patientId = 1;
                 patientId <= numberOfPatients;
                 patientId++) {

                final int id = patientId;

                executor.submit(() -> processBooking(id));
            }

            // Stop accepting new tasks
            // Previously submitted tasks continue running
            executor.shutdown();

            // Wait until all submitted booking tasks finish
            boolean completed = executor.awaitTermination(
                    1, TimeUnit.HOURS
            );

            // Handle the situation where tasks do not finish in time
            if (!completed) {

                System.err.println(
                        "Timeout: Not all bookings completed within one hour."
                );

                executor.shutdownNow();

                // Wait briefly for interrupted tasks to stop
                if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                    System.err.println(
                            "Some booking tasks may still be running."
                    );
                }
            }

        } catch (InterruptedException e) {

            // Cancel outstanding tasks if the main thread is interrupted
            executor.shutdownNow();

            // Restore the interrupt status
            Thread.currentThread().interrupt();

            System.err.println(
                    "Booking process was interrupted."
            );

        } catch (Exception e) {

            // Handle unexpected errors in the coordinator thread
            executor.shutdownNow();

            System.err.println(
                    "Error while processing bookings: " +
                            e.getMessage()
            );

        } finally {

            // Stop the timer after the processing attempt
            stats.stopTimer();
        }
    }

    /**
     * Processes one patient's booking.
     *
     * This method runs inside a virtual thread.
     * It contacts all three external services.
     */
    private void processBooking(int patientId) {

        try {

            // Step 1: Contact the patient records database
            callPatientRecordsDatabase(patientId);

            // Step 2: Contact the clinic scheduling system
            callClinicSchedulingSystem(patientId);

            // Step 3: Send SMS/email confirmation
            callConfirmationService(patientId);

            // Record the booking as successful
            stats.recordSuccess();

            log(
                    "Patient " + patientId +
                            ": Booking CONFIRMED"
            );

        } catch (ServiceException e) {

            // Record a failed booking caused by a service failure
            stats.recordFailure();

            log(
                    "Patient " + patientId +
                            ": Booking FAILED - " + e.getMessage()
            );

        } catch (InterruptedException e) {

            // Restore the interrupt status of this virtual thread
            Thread.currentThread().interrupt();

            // Record the interrupted booking as failed
            stats.recordFailure();

            log(
                    "Patient " + patientId +
                            ": Booking FAILED - Interrupted"
            );

        } catch (Exception e) {

            // Handle any unexpected booking error
            stats.recordFailure();

            log(
                    "Patient " + patientId +
                            ": Booking FAILED - Unexpected error: " +
                            e.getMessage()
            );
        }
    }

    // Simulates communication with the patient records database
    private void callPatientRecordsDatabase(int patientId)
            throws ServiceException, InterruptedException {

        simulateExternalCall("Patient records database");
    }

    // Simulates communication with the clinic scheduling system
    private void callClinicSchedulingSystem(int patientId)
            throws ServiceException, InterruptedException {

        simulateExternalCall("Clinic scheduling system");
    }

    // Simulates sending an SMS/email confirmation
    private void callConfirmationService(int patientId)
            throws ServiceException, InterruptedException {

        simulateExternalCall("SMS/email confirmation service");
    }

    /**
     * Simulates an external service call.
     *
     * A random delay represents network or service response time.
     * A random failure represents a service timeout or outage.
     */
    private void simulateExternalCall(String serviceName)
            throws ServiceException, InterruptedException {

        // Generate a random delay between 200 and 2000 milliseconds
        ThreadLocalRandom random = ThreadLocalRandom.current();

        int delay = random.nextInt(
                MIN_DELAY_MS,
                MAX_DELAY_MS + 1
        );

        // Simulate waiting for the external service
        Thread.sleep(delay);

        // Randomly simulate an external service failure
        if (random.nextDouble() < SERVICE_FAILURE_PROBABILITY) {

            throw new ServiceException(
                    serviceName +
                            " timed out after " + delay + " ms"
            );
        }
    }

    // Prints an individual booking result when enabled
    private void log(String message) {

        if (PRINT_INDIVIDUAL_RESULTS) {
            System.out.println(message);
        }
    }

    /**
     * Main method.
     *
     * By default, the system tests 10,000 and 250,000 patients.
     * You can also provide custom patient numbers as arguments.
     */
    public static void main(String[] args) {

        // Use command-line arguments if provided
        // Otherwise, run the two required test sizes
        int[] runs;

        if (args.length > 0) {

            runs = Arrays.stream(args)
                    .mapToInt(Integer::parseInt)
                    .toArray();

        } else {

            runs = new int[]{10_000, 250_000};
        }

        // Execute each test separately
        for (int patients : runs) {

            System.out.println(
                    "\n########## RUN: " +
                            patients +
                            " PATIENTS ##########"
            );

            // Create a new statistics object for each test
            BookingStats stats = new BookingStats();

            // Create the booking system
            NewBookingSystem system =
                    new NewBookingSystem(stats);

            // Process all patient bookings
            system.processAllBookings(patients);

            // Display final booking statistics
            stats.displayResults();
        }
    }
}