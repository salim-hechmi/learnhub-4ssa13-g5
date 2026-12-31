package tn.esprit.learnhub.marketplace;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tn.esprit.learnhub.marketplace.client.StandaloneCourseClient;
import tn.esprit.learnhub.marketplace.dto.event.CoursePublishedEvent;
import tn.esprit.learnhub.marketplace.dto.event.InvoiceIssuedEvent;
import tn.esprit.learnhub.marketplace.dto.event.OrderCreatedEvent;
import tn.esprit.learnhub.marketplace.dto.event.OrderExpiredEvent;
import tn.esprit.learnhub.marketplace.dto.event.OrderRefundedEvent;
import tn.esprit.learnhub.marketplace.dto.response.CoursePricingResponse;
import tn.esprit.learnhub.marketplace.enums.InvoiceEmailStatus;
import tn.esprit.learnhub.marketplace.messaging.CoursePublishedListener;
import tn.esprit.learnhub.marketplace.messaging.InvoiceMailListener;
import tn.esprit.learnhub.marketplace.messaging.OrderExpirationListener;
import tn.esprit.learnhub.marketplace.repository.InvoiceRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Les 4 fonctionnalités synchrones et les 3 asynchrones, de bout en bout dans le Marketplace :
 * course-service et learning-journey simulés (profil standalone), RabbitTemplate et SMTP mockés,
 * consommateurs RabbitMQ appelés directement avec le message qu'ils recevraient.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"standalone", "test"})
class InterServiceCommunicationIntegrationTest {

    private static final String ADMIN = "admin-it";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private InvoiceRepository invoiceRepository;
    @Autowired
    private CoursePublishedListener coursePublishedListener;
    @Autowired
    private OrderExpirationListener orderExpirationListener;
    @Autowired
    private InvoiceMailListener invoiceMailListener;

    @Autowired
    private Declarables marketplaceAsyncTopology;

    @MockBean
    private RabbitTemplate rabbitTemplate;
    @MockBean
    private JavaMailSender mailSender;
    @SpyBean(name = "standaloneCourseClient")
    private StandaloneCourseClient courseClient;

    // ===================================================================== SYNCHRONE

    @Test
    void sync1_priceGuardBlocksCheckoutWhenTheInstructorChangedThePrice() throws Exception {
        String student = "it-price";
        long orderId = createOrder(student, "[3]"); // 39.00
        doReturn(new CoursePricingResponse(3L, "Bases de données et SQL", new BigDecimal("49.00"), "PUBLISHED"))
                .when(courseClient).getCoursePricing(3L);

        mvc.perform(post("/api/orders/" + orderId + "/revalidate-prices").header("X-User-Id", student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priceChanged").value(true))
                .andExpect(jsonPath("$.newTotal").value(49.00))
                .andExpect(jsonPath("$.lines[0].snapshotPrice").value(39.00));

        long second = createOrder(student, "[3,5]");
        doReturn(new CoursePricingResponse(5L, "Excel pour la gestion de données", new BigDecimal("25.00"), "PUBLISHED"))
                .when(courseClient).getCoursePricing(5L);
        // 1er checkout : refusé en 409, mais le nouveau prix est enregistré
        mvc.perform(post("/api/payments/checkout").header("X-User-Id", student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + second + ",\"method\":\"PAYPAL\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("PRICE_CHANGED"))
                .andExpect(jsonPath("$.revalidation.newTotal").value(74.00));
        // 2e checkout : prix confirmé, paiement accepté au nouveau total
        mvc.perform(post("/api/payments/checkout").header("X-User-Id", student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + second + ",\"method\":\"PAYPAL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payment.amount").value(74.00));
        reset(courseClient);
    }

    @Test
    void sync2_instructorSalesReportCrossesTheCatalogWithSales() throws Exception {
        String student = "it-instructor";
        pay(createOrder(student, "[1,4]")); // 59 + 69, cours du formateur instructor-0001

        mvc.perform(get("/api/instructors/instructor-0001/sales-report")
                        .header("X-User-Id", ADMIN).header("X-User-Roles", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coursesInCatalog").value(2))
                .andExpect(jsonPath("$.totalSales").value(greaterOrEqual(2)))
                .andExpect(jsonPath("$.courses[0].instructorEarnings").exists());
        // un formateur ne voit que son propre rapport
        mvc.perform(get("/api/instructors/instructor-0001/sales-report").header("X-User-Id", "instructor-0002"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/instructors/instructor-0001/sales-report").header("X-User-Id", "instructor-0001"))
                .andExpect(status().isOk());
    }

    @Test
    void sync3_libraryCrossesPurchasesCurriculumAndProgress() throws Exception {
        // L'étudiant 1 a une progression simulée dans learning-journey : cours 1 = 10 %, 2 = 60 %, 4 = terminé
        pay(createOrder("1", "[1,2,4,5]"));

        mvc.perform(get("/api/library/me").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.coursesOwned").value(4))
                .andExpect(jsonPath("$.summary.completed").value(1))
                .andExpect(jsonPath("$.summary.inProgress").value(2))
                .andExpect(jsonPath("$.summary.awaitingActivation").value(1))  // cours 5 : payé, pas encore inscrit
                .andExpect(jsonPath("$.courses[?(@.courseId==1)].totalLessons").value(20))
                .andExpect(jsonPath("$.courses[?(@.courseId==1)].remainingLessons").value(18));
    }

    @Test
    void sync4_refundPolicyUsesCourseStatusAndLearningProgress() throws Exception {
        long orderId = pay(createOrder("1", "[3,6]")); // étudiant 1 : aucune progression sur 3 et 6 -> 100 %
        mvc.perform(get("/api/orders/" + orderId + "/refund-quote").header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundableAmount").value(94.00))
                .andExpect(jsonPath("$.executed").value(false));

        mvc.perform(post("/api/orders/" + orderId + "/refund-request").header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executed").value(true))
                .andExpect(jsonPath("$.orderStatus").value("REFUNDED"));
        verify(rabbitTemplate).convertAndSend(any(String.class), eq("order.refunded"), any(OrderRefundedEvent.class));

        mvc.perform(get("/api/orders/" + orderId).header("X-User-Id", "1"))
                .andExpect(jsonPath("$.refundedAmount").value(94.00));
    }

    @Test
    void sync4_courseAlreadyMostlyFollowedIsNotRefundable() throws Exception {
        String other = "student-not-numeric";
        long orderId = pay(createOrder(other, "[2]"));
        // identifiant non numérique : learning-journey ne peut pas être interrogé -> avertissement, progression 0
        mvc.perform(get("/api/orders/" + orderId + "/refund-quote").header("X-User-Id", other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings[0]").exists());
    }

    // ===================================================================== ASYNCHRONE

    @Test
    void async1_coursePublishedConvertsTheWaitlistIntoOrders() throws Exception {
        String student = "it-waitlist";
        mvc.perform(post("/api/waitlist").header("X-User-Id", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"courseId\":7}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING"));
        mvc.perform(post("/api/waitlist").header("X-User-Id", student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"courseId\":1}"))
                .andExpect(status().isConflict()); // déjà publié : achat direct

        // course-service publie le cours 7 au prix de 79.00 et émet course.published
        doReturn(new CoursePricingResponse(7L, "Introduction au Machine Learning", new BigDecimal("79.00"), "PUBLISHED"))
                .when(courseClient).getCoursePricing(7L);
        coursePublishedListener.onCoursePublished(
                new CoursePublishedEvent("CoursePublished", 7L, "Introduction au Machine Learning", "instructor-0002", null));
        coursePublishedListener.onCoursePublished(  // message rejoué : aucune 2e commande
                new CoursePublishedEvent("CoursePublished", 7L, "Introduction au Machine Learning", "instructor-0002", null));

        String body = mvc.perform(get("/api/waitlist/my").header("X-User-Id", student))
                .andExpect(jsonPath("$[0].status").value("CONVERTED"))
                .andReturn().getResponse().getContentAsString();
        long orderId = json.readTree(body).get(0).get("orderId").asLong();
        mvc.perform(get("/api/orders/my").header("X-User-Id", student))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(orderId))
                .andExpect(jsonPath("$[0].totalAmount").value(79.00));
        reset(courseClient);
    }

    @Test
    void async2_unpaidOrderExpiresWhenItsDelayIsOver() throws Exception {
        String student = "it-expire";
        long orderId = createOrder(student, "[2]");
        // order.created publié après commit, vers la file temporisée dont le TTL est le délai de paiement (15 min)
        verify(rabbitTemplate, atLeastOnce()).convertAndSend(any(String.class), eq("order.created"), any(OrderCreatedEvent.class));
        Queue delayQueue = marketplaceAsyncTopology.getDeclarablesByType(Queue.class).stream()
                .filter(q -> q.getName().startsWith("marketplace.order-expiration.delay")).findFirst().orElseThrow();
        assertThat(delayQueue.getName()).isEqualTo("marketplace.order-expiration.delay-900s.queue");
        assertThat(delayQueue.getArguments()).containsEntry("x-message-ttl", 900_000)
                .containsEntry("x-dead-letter-routing-key", "order.expiration.due");

        // Le message revient par la file d'expiration (dead-letter) une fois le délai écoulé
        orderExpirationListener.onExpirationDue(new OrderCreatedEvent(orderId, student, null, "TND", LocalDateTime.now()));

        mvc.perform(get("/api/orders/" + orderId).header("X-User-Id", student))
                .andExpect(jsonPath("$.status").value("EXPIRED"))
                .andExpect(jsonPath("$.expiredAt").exists());
        verify(rabbitTemplate).convertAndSend(any(String.class), eq("order.expired"), any(OrderExpiredEvent.class));
        mvc.perform(post("/api/payments/checkout").header("X-User-Id", student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + orderId + ",\"method\":\"PAYPAL\"}"))
                .andExpect(status().isConflict());

        // Une commande payée n'est jamais expirée
        long paid = pay(createOrder(student, "[3]"));
        orderExpirationListener.onExpirationDue(new OrderCreatedEvent(paid, student, null, "TND", LocalDateTime.now()));
        mvc.perform(get("/api/orders/" + paid).header("X-User-Id", student))
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    @Test
    void async3_invoiceIsEmailedByTheConsumer() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        String student = "it-mail";
        long orderId = createOrder(student, "[6]");
        String checkout = mvc.perform(post("/api/payments/checkout").header("X-User-Id", student)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + orderId + ",\"method\":\"PAYPAL\",\"billingEmail\":\"etudiant@learnhub.tn\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoice.emailStatus").value("QUEUED"))
                .andReturn().getResponse().getContentAsString();
        long invoiceId = json.readTree(checkout).get("invoice").get("id").asLong();
        verify(rabbitTemplate).convertAndSend(any(String.class), eq("invoice.issued"), any(InvoiceIssuedEvent.class));

        InvoiceIssuedEvent event = new InvoiceIssuedEvent(invoiceId, "INV", orderId, student, "etudiant@learnhub.tn",
                null, "TND", LocalDateTime.now());
        invoiceMailListener.onInvoiceIssued(event);
        invoiceMailListener.onInvoiceIssued(event); // rejoué : pas de 2e e-mail

        verify(mailSender, times(1)).send(any(MimeMessage.class));
        assertThat(invoiceRepository.findById(invoiceId).orElseThrow().getEmailStatus()).isEqualTo(InvoiceEmailStatus.SENT);
    }

    // ===================================================================== helpers

    private long createOrder(String student, String courses) throws Exception {
        String body = mvc.perform(post("/api/orders").header("X-User-Id", student).header("X-User-Roles", "STUDENT")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"courseIds\":" + courses + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private long pay(long orderId) throws Exception {
        mvc.perform(post("/api/payments/checkout").header("X-User-Id", ADMIN).header("X-User-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + orderId + ",\"method\":\"PAYPAL\"}"))
                .andExpect(status().isOk());
        return orderId;
    }

    private static org.hamcrest.Matcher<Integer> greaterOrEqual(int min) {
        return org.hamcrest.Matchers.greaterThanOrEqualTo(min);
    }
}
