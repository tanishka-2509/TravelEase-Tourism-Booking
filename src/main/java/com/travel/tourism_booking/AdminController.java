
package com.travel.tourism_booking;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.Month;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;

    @Value("${app.admin.email}")
    private String adminEmail;

    public AdminController(
            UserRepository userRepository,
            BookingRepository bookingRepository) {
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
    }

    private User getAdmin(HttpSession session) {

        if (session == null) return null;

        Object userId = session.getAttribute("userId");

        if (!(userId instanceof Long)) return null;

        User user = userRepository.findById((Long) userId)
                .orElse(null);

        if (user == null || user.getEmail() == null
                || adminEmail == null
                || !user.getEmail().equalsIgnoreCase(adminEmail)) {
            return null;
        }

        return user;
    }

    // ADMIN DASHBOARD
    @GetMapping("/dashboard")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getDashboard(HttpSession session) {

        if (getAdmin(session) == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Admin access denied"));
        }

        List<User> users = userRepository.findAll();
        List<Booking> bookings = bookingRepository.findAll();

        List<Map<String, Object>> userList = users.stream()
                .map(user -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", user.getId());
                    map.put("fullName", user.getFullName());
                    map.put("email", user.getEmail());
                    map.put("mobile", user.getMobile());
                    return map;
                })
                .toList();

        List<Map<String, Object>> bookingList = bookings.stream()
                .map(booking -> {
                    Map<String, Object> map = new HashMap<>();

                    map.put("id", booking.getId());
                    map.put("fullName", booking.getFullName());
                    map.put("mobile", booking.getMobile());
                    map.put("destination", booking.getDestination());
                    map.put("travelDate",
                            booking.getTravelDate() == null
                                    ? "" : booking.getTravelDate().toString());
                    map.put("passengers",
                            booking.getPassengers() == null
                                    ? 0 : booking.getPassengers());
                    map.put("totalPrice",
                            booking.getTotalPrice() == null
                                    ? 0.0 : booking.getTotalPrice());
                    map.put("status",
                            booking.getStatus() == null
                                    ? "" : booking.getStatus());
                    map.put("userEmail",
                            booking.getUser() == null
                                    ? "" : booking.getUser().getEmail());

                    map.put("paymentMethod", booking.getPaymentMethod());
                    map.put("paymentStatus", booking.getPaymentStatus());
                    map.put("paymentReference", booking.getPaymentReference());
                    map.put("paymentDate",
                            booking.getPaymentDate() == null
                                    ? null : booking.getPaymentDate().toString());

                    return map;
                })
                .toList();

        long confirmed = bookings.stream()
                .filter(b -> "Confirmed".equalsIgnoreCase(b.getStatus()))
                .count();

        long cancelled = bookings.stream()
                .filter(b -> "Cancelled".equalsIgnoreCase(b.getStatus()))
                .count();

        long completed = bookings.stream()
                .filter(b -> "Completed".equalsIgnoreCase(b.getStatus()))
                .count();

        long totalPassengers = bookings.stream()
                .filter(b -> !"Cancelled".equalsIgnoreCase(b.getStatus()))
                .mapToLong(b -> b.getPassengers() == null
                        ? 0 : b.getPassengers())
                .sum();

        long successfulPayments = bookings.stream()
                .filter(b -> "SUCCESS".equalsIgnoreCase(b.getPaymentStatus()))
                .count();

        long failedPayments = bookings.stream()
                .filter(b -> "FAILED".equalsIgnoreCase(b.getPaymentStatus()))
                .count();

        // Collected demo revenue: sum of successful payments.
        // No refund tracking exists in this demo project.
        double totalRevenue = bookings.stream()
                .filter(b -> "SUCCESS".equalsIgnoreCase(b.getPaymentStatus()))
                .mapToDouble(b -> b.getTotalPrice() == null
                        ? 0.0 : b.getTotalPrice())
                .sum();

        int currentYear = LocalDate.now().getYear();

        List<Map<String, Object>> monthlyBookings = new ArrayList<>();
        List<Map<String, Object>> monthlyRevenue = new ArrayList<>();

        for (Month month : Month.values()) {

            long count = bookings.stream()
                    .filter(b -> b.getTravelDate() != null)
                    .filter(b -> b.getTravelDate().getYear() == currentYear)
                    .filter(b -> b.getTravelDate().getMonth() == month)
                    .count();

            double revenue = bookings.stream()
                    .filter(b -> b.getTravelDate() != null)
                    .filter(b -> b.getTravelDate().getYear() == currentYear)
                    .filter(b -> b.getTravelDate().getMonth() == month)
                    .filter(b -> "SUCCESS".equalsIgnoreCase(b.getPaymentStatus()))
                    .mapToDouble(b -> b.getTotalPrice() == null
                            ? 0.0 : b.getTotalPrice())
                    .sum();

            monthlyBookings.add(Map.of(
                    "month", month.name(),
                    "bookings", count
            ));

            monthlyRevenue.add(Map.of(
                    "month", month.name(),
                    "revenue", revenue
            ));
        }

        Map<String, Long> destinationStats = bookings.stream()
                .filter(b -> b.getDestination() != null)
                .collect(Collectors.groupingBy(
                        Booking::getDestination,
                        Collectors.counting()
                ));

        Map<String, Object> dashboardData = new HashMap<>();

        dashboardData.put("totalUsers", users.size());
        dashboardData.put("totalBookings", bookings.size());
        dashboardData.put("confirmedBookings", confirmed);
        dashboardData.put("cancelledBookings", cancelled);
        dashboardData.put("completedBookings", completed);
        dashboardData.put("totalPassengers", totalPassengers);

        dashboardData.put("successfulPayments", successfulPayments);
        dashboardData.put("failedPayments", failedPayments);
        dashboardData.put("totalRevenue", totalRevenue);

        dashboardData.put("monthlyBookings", monthlyBookings);
        dashboardData.put("monthlyRevenue", monthlyRevenue);
        dashboardData.put("destinationStats", destinationStats);

        dashboardData.put("users", userList);
        dashboardData.put("bookings", bookingList);

        return ResponseEntity.ok(dashboardData);
    }

    // UPDATE BOOKING STATUS
    @PutMapping("/bookings/{id}/status")
    @Transactional
    public ResponseEntity<?> updateBookingStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> request,
            HttpSession session) {

        if (getAdmin(session) == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Admin access denied"));
        }

        String status = request == null ? null : request.get("status");

        List<String> allowedStatuses = List.of(
                "Pending Payment",
                "Confirmed",
                "Cancelled",
                "Completed",
                "Payment Failed"
        );

        if (status == null || !allowedStatuses.contains(status)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid booking status"));
        }

        Booking booking = bookingRepository.findById(id).orElse(null);

        if (booking == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "Booking not found"));
        }

        String paymentStatus = booking.getPaymentStatus();

        if (("Confirmed".equals(status) || "Completed".equals(status))
                && !"SUCCESS".equalsIgnoreCase(paymentStatus)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message",
                            "Booking cannot be confirmed or completed without successful payment."));
        }

        if ("Pending Payment".equals(status)
                && "SUCCESS".equalsIgnoreCase(paymentStatus)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message",
                            "A successfully paid booking cannot be changed to Pending Payment."));
        }

        if ("Payment Failed".equals(status)
                && !"FAILED".equalsIgnoreCase(paymentStatus)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message",
                            "Payment Failed status can only be used when payment has failed."));
        }

        booking.setStatus(status);
        bookingRepository.save(booking);

        return ResponseEntity.ok(Map.of(
                "message", "Booking status updated successfully",
                "status", booking.getStatus()
        ));
    }
}
