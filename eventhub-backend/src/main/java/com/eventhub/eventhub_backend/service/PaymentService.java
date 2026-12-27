//package com.eventhub.eventhub_backend.service;
//
//import com.eventhub.eventhub_backend.dto.BookingResponse;
//import com.eventhub.eventhub_backend.dto.PaymentResponse;
//import com.eventhub.eventhub_backend.entity.Booking;
//import com.eventhub.eventhub_backend.entity.Payment;
//import com.eventhub.eventhub_backend.entity.Ticket;
//import com.eventhub.eventhub_backend.enums.BookingStatus;
//import com.eventhub.eventhub_backend.enums.PaymentStatus;
//import com.eventhub.eventhub_backend.repository.BookingRepository;
//import com.eventhub.eventhub_backend.repository.PaymentRepository;
//import com.eventhub.eventhub_backend.repository.TicketRepository;
//import lombok.RequiredArgsConstructor;
//import org.springframework.http.HttpStatus;
//import org.springframework.stereotype.Service;
//import org.springframework.transaction.annotation.Propagation;
//import org.springframework.transaction.annotation.Transactional;
//import org.springframework.web.server.ResponseStatusException;
//import com.eventhub.eventhub_backend.mail.NotificationService;
//
//import java.time.LocalDateTime;
//import java.util.List;
//import java.util.Optional;
//
//@Service
//@RequiredArgsConstructor
//public class PaymentService {
//
//    private final BookingRepository bookingRepository;
//    private final TicketRepository ticketRepository;
//    private final PaymentRepository paymentRepository;
//    private final MockPaymentGateway gateway;
//    private final NotificationService notificationService;
//
//    @Transactional
//    public PaymentResponse pay(Long bookingId, Long userId, String cardLast4) {
//        // Locking the booking row means a double-click, a cancel and the expiry job take turns
//        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
//                .filter(b -> b.getUser().getId().equals(userId))
//                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
//
//        if (booking.getStatus() == BookingStatus.CONFIRMED) {
//            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking is already paid");
//        }
//        if (booking.getStatus() != BookingStatus.PENDING) {
//            throw new ResponseStatusException(HttpStatus.CONFLICT,
//                    "This booking was cancelled, so it can no longer be paid");
//        }
//        if (booking.getExpiresAt() != null && !booking.getExpiresAt().isAfter(LocalDateTime.now())) {
//            throw new ResponseStatusException(HttpStatus.CONFLICT,
//                    "The payment window has expired and the tickets were released");
//        }
//
//        MockPaymentGateway.Result result = gateway.charge(cardLast4, booking.getTotalAmount());
//
//        // Every attempt is recorded, successful or not
//        Payment payment = new Payment();
//        payment.setBooking(booking);
//        payment.setAmount(booking.getTotalAmount());
//        payment.setCardLast4(cardLast4);
//        payment.setStatus(result.success() ? PaymentStatus.SUCCESS : PaymentStatus.FAILED);
//        payment.setReference(result.reference());
//        payment.setFailureReason(result.success() ? null : result.message());
//        paymentRepository.save(payment);
//
//        if (result.success()) {
//            booking.setStatus(BookingStatus.CONFIRMED);
//            booking.setExpiresAt(null);
//            notificationService.bookingConfirmed(booking, false);
//        }
//
//        List<Ticket> tickets = ticketRepository.findByBookingIdIn(List.of(booking.getId()));
//        return new PaymentResponse(result.success(), result.message(), result.reference(),
//                BookingResponse.from(booking, tickets));
//    }
//
//    /** Records a refund if this booking was paid. Must run inside the cancellation's transaction. */
//    @Transactional(propagation = Propagation.MANDATORY)
//    public void refundIfPaid(Booking booking) {
//        Optional<Payment> paid =
//                paymentRepository.findFirstByBookingIdAndStatusOrderByIdDesc(booking.getId(), PaymentStatus.SUCCESS);
//        if (paid.isEmpty()
//                || paymentRepository.existsByBookingIdAndStatus(booking.getId(), PaymentStatus.REFUNDED)) {
//            return;
//        }
//
//        Payment refund = new Payment();
//        refund.setBooking(booking);
//        refund.setAmount(paid.get().getAmount());
//        refund.setCardLast4(paid.get().getCardLast4());
//        refund.setStatus(PaymentStatus.REFUNDED);
//        refund.setReference(gateway.newReference("REFUND"));
//        paymentRepository.save(refund);
//    }
//}


package com.eventhub.eventhub_backend.service;

import com.eventhub.eventhub_backend.dto.BookingResponse;
import com.eventhub.eventhub_backend.dto.PaymentResponse;
import com.eventhub.eventhub_backend.entity.Booking;
import com.eventhub.eventhub_backend.entity.Payment;
import com.eventhub.eventhub_backend.entity.Ticket;
import com.eventhub.eventhub_backend.enums.BookingStatus;
import com.eventhub.eventhub_backend.enums.PaymentStatus;
import com.eventhub.eventhub_backend.mail.NotificationService;
import com.eventhub.eventhub_backend.payment.RazorpayClient;
import com.eventhub.eventhub_backend.repository.BookingRepository;
import com.eventhub.eventhub_backend.repository.PaymentRepository;
import com.eventhub.eventhub_backend.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final BookingRepository bookingRepository;
    private final TicketRepository ticketRepository;
    private final PaymentRepository paymentRepository;
    private final MockPaymentGateway gateway;
    private final NotificationService notificationService;
    private final RazorpayClient razorpay;

    public static long toPaise(BigDecimal rupees) {
        return rupees.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    // ---------- the test card form (only when Razorpay is not set up) ----------


    @Transactional
    public PaymentResponse pay(Long bookingId, Long userId, String cardLast4) {
        if (razorpay.isConfigured()) {
            // Otherwise anyone could skip the real payment by calling this endpoint directly
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use the online payment option to pay for this booking");
        }

        // Locking the booking row means a double-click, a cancel and the expiry job take turns
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .filter(b -> b.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        requirePayable(booking);

        MockPaymentGateway.Result result = gateway.charge(cardLast4, booking.getTotalAmount());

        // Every attempt is recorded, successful or not
        Payment payment = new Payment();
        payment.setBooking(booking);
        payment.setAmount(booking.getTotalAmount());
        payment.setCardLast4(cardLast4);
        payment.setStatus(result.success() ? PaymentStatus.SUCCESS : PaymentStatus.FAILED);
        payment.setReference(result.reference());
        payment.setFailureReason(result.success() ? null : result.message());
        paymentRepository.save(payment);

        if (result.success()) {
            booking.setStatus(BookingStatus.CONFIRMED);
            booking.setExpiresAt(null);
            notificationService.bookingConfirmed(booking, false);
        }

        List<Ticket> tickets = ticketRepository.findByBookingIdIn(List.of(booking.getId()));
        return new PaymentResponse(result.success(), result.message(), result.reference(),
                BookingResponse.from(booking, tickets));
    }

    // ---------- online payments (Razorpay) ----------

    /** Checks that the booking can still be paid and returns the amount. */
    @Transactional(readOnly = true)
    public BigDecimal payableAmount(Long bookingId, Long userId) {
        Booking booking = bookingRepository.findById(bookingId)
                .filter(b -> b.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
        requirePayable(booking);
        return booking.getTotalAmount();
    }

    /**
     * Marks the booking paid for a payment that has already been verified with Razorpay.
     * Any 409 means this payment did not confirm the booking, and the caller refunds it.
     */
    @Transactional
    public PaymentResponse confirmOnline(Long bookingId, Long userId, String paymentId, long paidPaise) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .filter(b -> b.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            Optional<Payment> paid = paymentRepository
                    .findFirstByBookingIdAndStatusOrderByIdDesc(bookingId, PaymentStatus.SUCCESS);
            if (paid.isPresent() && paymentId.equals(paid.get().getReference())) {
                // The browser sent the same confirmation twice: answer the same way
                List<Ticket> tickets = ticketRepository.findByBookingIdIn(List.of(bookingId));
                return new PaymentResponse(true, "Payment successful", paymentId,
                        BookingResponse.from(booking, tickets));
            }
        }
        requirePayable(booking);
        if (toPaise(booking.getTotalAmount()) != paidPaise) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The paid amount does not match this booking");
        }

        Payment payment = new Payment();
        payment.setBooking(booking);
        payment.setAmount(booking.getTotalAmount());
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setReference(paymentId);
        paymentRepository.save(payment);

        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setExpiresAt(null);
        notificationService.bookingConfirmed(booking, false);

        List<Ticket> tickets = ticketRepository.findByBookingIdIn(List.of(bookingId));
        return new PaymentResponse(true, "Payment successful", paymentId, BookingResponse.from(booking, tickets));
    }

    /** Keeps a trace of a payment that could not be applied and was refunded automatically. */
    @Transactional
    public void recordAutoRefund(Long bookingId, String paymentId, BigDecimal amount, String refundId, String reason) {
        String note = "Not applied, refunded automatically (" + refundId + ") for " + paymentId + ": " + reason;
        Payment payment = new Payment();
        payment.setBooking(bookingRepository.getReferenceById(bookingId));
        payment.setAmount(amount);
        // FAILED, not REFUNDED: a later real refund of the booking must still go through
//        payment.setStatus(PaymentStatus.FAILED);
//        payment.setReference(paymentId);
        payment.setStatus(PaymentStatus.REFUND_PENDING);
        payment.setReference(refundId);
        payment.setFailureReason(note.length() > 200 ? note.substring(0, 200) : note);
        paymentRepository.save(payment);
    }

    // ---------- refunds ----------

    /** Records a refund if this booking was paid. Must run inside the cancellation's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void refundIfPaid(Booking booking) {
        Optional<Payment> paid =
                paymentRepository.findFirstByBookingIdAndStatusOrderByIdDesc(booking.getId(), PaymentStatus.SUCCESS);
        if (paid.isEmpty()
                || paymentRepository.existsByBookingIdAndStatus(booking.getId(), PaymentStatus.REFUNDED)) {
            return;
        }

        Payment original = paid.get();
        String reference;
        if (original.getReference() != null && original.getReference().startsWith("pay_")) {
            // A real Razorpay payment: the money goes back through Razorpay.
            // If that fails, the exception stops the cancellation instead of losing track of the money.
            reference = razorpay.refund(original.getReference(), toPaise(original.getAmount()));
        } else {
            reference = gateway.newReference("REFUND");
        }

        Payment refund = new Payment();
        refund.setBooking(booking);
        refund.setAmount(original.getAmount());
        refund.setCardLast4(original.getCardLast4());
//        refund.setStatus(PaymentStatus.REFUNDED);
        refund.setStatus(
                original.getReference() != null && original.getReference().startsWith("pay_")
                        ? PaymentStatus.REFUND_PENDING
                        : PaymentStatus.REFUNDED
        );
        refund.setReference(reference);
        paymentRepository.save(refund);
    }

    @Transactional
    public void recordFailedOnline(
            Long bookingId,
            String paymentId,
            long amountPaise,
            String reason) {

        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Booking not found"));

        Optional<Payment> existing =
                paymentRepository.findFirstByReferenceOrderByIdDesc(paymentId);

        if (existing.isPresent()) {
            return;
        }

        Payment payment = new Payment();
        payment.setBooking(booking);
        payment.setAmount(BigDecimal.valueOf(amountPaise, 2));
        payment.setStatus(PaymentStatus.FAILED);
        payment.setReference(paymentId);


        String safeReason = reason == null ? "Payment failed" : reason;
        payment.setFailureReason(
                safeReason.length() > 200 ? safeReason.substring(0, 200) : safeReason
        );

        paymentRepository.save(payment);
    }

//    @Transactional
//    public void markRefundProcessed(String refundId) {
//        Payment refund = paymentRepository
//                .findFirstByReferenceOrderByIdDesc(refundId)
//                .orElseThrow(() -> new ResponseStatusException(
//                        HttpStatus.NOT_FOUND, "Refund record not found"));
//
//        if (refund.getStatus() == PaymentStatus.REFUND_PENDING) {
//            refund.setStatus(PaymentStatus.REFUNDED);
//        }
//    }

//    @Transactional
//    public void markRefundProcessed(String refundId, String paymentId) {
//
//        // First, check whether a refund record already exists.
//        Optional<Payment> existingRefund =
//                paymentRepository.findFirstByReferenceOrderByIdDesc(refundId);
//
//        if (existingRefund.isPresent()) {
//            Payment refund = existingRefund.get();
//
//            if (refund.getStatus() == PaymentStatus.REFUND_PENDING) {
//                refund.setStatus(PaymentStatus.REFUNDED);
//            }
//
//            return;
//        }
//
//        // No refund record exists, so update the original payment.
//        Payment original = paymentRepository
//                .findFirstByReferenceOrderByIdDesc(paymentId)
//                .orElseThrow(() -> new ResponseStatusException(
//                        HttpStatus.NOT_FOUND, "Original payment record not found"));
//
//        if (original.getStatus() == PaymentStatus.SUCCESS) {
//            original.setStatus(PaymentStatus.REFUNDED);
//        }
//    }

    @Transactional
    public Long markRefundProcessed(String refundId, String paymentId) {

        Optional<Payment> existingRefund =
                paymentRepository.findFirstByReferenceOrderByIdDesc(refundId);

        if (existingRefund.isPresent()) {
            Payment refund = existingRefund.get();

            if (refund.getStatus() == PaymentStatus.REFUND_PENDING) {
                refund.setStatus(PaymentStatus.REFUNDED);
            }

            return refund.getBooking().getId();
        }

        Payment original = paymentRepository
                .findFirstByReferenceOrderByIdDesc(paymentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Original payment record not found"));

        if (original.getStatus() == PaymentStatus.SUCCESS) {
            original.setStatus(PaymentStatus.REFUNDED);
        }

        return original.getBooking().getId();
    }
    @Transactional
    public void confirmOnlineFromWebhook(
            Long bookingId,
            String paymentId,
            long amountPaise) {

        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Booking not found"));

        confirmOnline(
                bookingId,
                booking.getUser().getId(),
                paymentId,
                amountPaise
        );
    }
    private void requirePayable(Booking booking) {
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking is already paid");
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking was cancelled, so it can no longer be paid");
        }
        if (booking.getExpiresAt() != null && !booking.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The payment window has expired and the tickets were released");
        }
    }
}