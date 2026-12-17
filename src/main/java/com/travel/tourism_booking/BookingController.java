
package com.travel.tourism_booking;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingRepository repository;
    private final UserRepository userRepository;

    public BookingController(
            BookingRepository repository,
            UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    // CREATE BOOKING
    @PostMapping
    public Booking createBooking(
            @RequestBody Booking booking,
            HttpSession session) {

        Long userId = (Long) session.getAttribute("userId");

        if (userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Please login before booking");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "User not found"));

        if (booking == null
                || booking.getFullName() == null
                || booking.getFullName().isBlank()
                || booking.getFullName().length() > 100
                || booking.getMobile() == null
                || !booking.getMobile().matches("[0-9]{10}")
                || booking.getDestination() == null
                || booking.getTravelDate() == null
                || booking.getTravelDate().isBefore(LocalDate.now())
                || booking.getPassengers() == null
                || booking.getPassengers() < 1
                || booking.getPassengers() > 20) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid booking details");
        }

        double price;

        switch (booking.getDestination()) {
            case "Ujjain":
                price = 2999;
                break;
            case "Kedarnath":
                price = 7999;
                break;
            case "Pithapuram":
                price = 3499;
                break;
            default:
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid destination");
        }

        booking.setFullName(booking.getFullName().trim());
        booking.setMobile(booking.getMobile().trim());
        booking.setTotalPrice(price * booking.getPassengers());

        booking.setStatus("Pending Payment");
        booking.setPaymentStatus("PENDING");
        booking.setPaymentMethod(null);
        booking.setPaymentReference(null);
        booking.setPaymentDate(null);
        booking.setUser(user);

        return repository.save(booking);
    }

    // DEMO PAYMENT REQUEST
    public static class PaymentRequest {

        private String paymentMethod;
        private String paymentOutcome;

        public String getPaymentMethod() {
            return paymentMethod;
        }

        public void setPaymentMethod(String paymentMethod) {
            this.paymentMethod = paymentMethod;
        }

        public String getPaymentOutcome() {
            return paymentOutcome;
        }

        public void setPaymentOutcome(String paymentOutcome) {
            this.paymentOutcome = paymentOutcome;
        }
    }

    // PROCESS DEMO PAYMENT
    @PostMapping("/{id}/payment")
    public Booking processPayment(
            @PathVariable Long id,
            @RequestBody PaymentRequest request,
            HttpSession session) {

        Long userId = (Long) session.getAttribute("userId");

        if (userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Please login first");
        }

        Booking booking = repository
                .findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Booking not found"));

        if ("Cancelled".equalsIgnoreCase(booking.getStatus())
                || "Completed".equalsIgnoreCase(booking.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Payment is not allowed for this booking");
        }

        if ("SUCCESS".equalsIgnoreCase(booking.getPaymentStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Payment is already completed");
        }

        if (request == null
                || request.getPaymentMethod() == null
                || request.getPaymentOutcome() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Payment details are required");
        }

        String method = request.getPaymentMethod().trim().toUpperCase();
        String outcome = request.getPaymentOutcome().trim().toUpperCase();

        if (!List.of("UPI", "CARD", "CASH").contains(method)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid payment method");
        }

        if (!List.of("SUCCESS", "FAILED").contains(outcome)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid demo payment outcome");
        }

        booking.setPaymentMethod(method);
        booking.setPaymentStatus(outcome);

        if ("SUCCESS".equals(outcome)) {

            booking.setStatus("Confirmed");

            booking.setPaymentReference(
                    "DEMO-" + UUID.randomUUID()
                            .toString()
                            .substring(0, 8)
                            .toUpperCase());

            booking.setPaymentDate(LocalDateTime.now());

        } else {

            // Failed payment is explicitly marked.
            // User can retry because FAILED is not SUCCESS.
            booking.setStatus("Payment Failed");
            booking.setPaymentReference(null);
            booking.setPaymentDate(null);
        }

        return repository.save(booking);
    }

    // VIEW ONLY OWN BOOKINGS
    @GetMapping
    public List<Booking> getBookings(HttpSession session) {

        Long userId = (Long) session.getAttribute("userId");

        if (userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Please login first");
        }

        return repository.findByUser_Id(userId);
    }

    // CANCEL ONLY OWN BOOKING
    @PutMapping("/{id}/cancel")
    public Booking cancelBooking(
            @PathVariable Long id,
            HttpSession session) {

        Long userId = (Long) session.getAttribute("userId");

        if (userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Please login first");
        }

        Booking booking = repository
                .findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Booking not found"));

        if ("Cancelled".equalsIgnoreCase(booking.getStatus())) {
            return booking;
        }

        if ("Confirmed".equalsIgnoreCase(booking.getStatus())
                || "Completed".equalsIgnoreCase(booking.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please contact admin to cancel a confirmed booking");
        }

        booking.setStatus("Cancelled");

        return repository.save(booking);
    }
}
