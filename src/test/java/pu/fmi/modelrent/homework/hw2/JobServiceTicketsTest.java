package pu.fmi.modelrent.homework.hw2;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pu.fmi.modelrent.exception.ModelRentException;
import pu.fmi.modelrent.external.BillingService;
import pu.fmi.modelrent.external.NotificationService;
import pu.fmi.modelrent.external.PaymentDeclinedException;
import pu.fmi.modelrent.model.Client;
import pu.fmi.modelrent.model.Job;
import pu.fmi.modelrent.model.enums.JobStatus;
import pu.fmi.modelrent.model.enums.Role;
import pu.fmi.modelrent.repository.ModelRepository;
import pu.fmi.modelrent.service.JobService;
import pu.fmi.modelrent.service.PriceCalculator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Домашна работа 2: Поддръжката на ModelRent.
 *
 * <p>Всички тестове от домашното се пишат в този клас. Полетата, анотациите, {@code @BeforeEach} и
 * помощните методи ги добавяте вие. Пример за тест към тикет: {@link TicketExampleTest}.
 */
class JobServiceTicketsTest {


    private BillingService billingService;
    private NotificationService notificationService;
    private JobService jobService;

    @BeforeEach
    void setUp() {
        billingService = mock(BillingService.class);
        notificationService = mock(NotificationService.class);

        jobService = new JobService(
                new ModelRepository(),
                new PriceCalculator(),
                notificationService,
                billingService
        );
    }

    private Job startJob(Client client, long tokens) {
        Job job = jobService.submitJob(
                client,
                "maritsa-small-1",
                tokens
        );

        jobService.startJob(job.getId());

        return job;
    }
    // ==================== Част 1. Тестът, на който никой не вярва ====================

    // 1а. Пуснете теста completeJobTest. Той се изпълнява 50 пъти, всички опити едновременно.
    //     Обяснете защо е бавен и защо понякога пада:
    //     напишете отговора като коментар над вашия тест от 1б.

  /*

  46 теста минават, 4 не, като средно се компилират за периода между 3 и 4 секунди. Причината за проблема е,
  че старият тест използва истинските реализации на BillingService и NotificationService , които могат да
  забавят изпълнението и да симулират отказ на плащане. Тестът понякога се проваля, защото банката може случайно
  да откаже плащането и да предизвика грешка "Payment declined".
  Използването на Mockito премахва забавянето и случайното поведение.

   */

    // 1б. Вашият тест: бърз и винаги с един и същ резултат.
    //     Когато е готов, изтрийте completeJobTest.

    @Test
    void shouldCompleteJobSuccessfully() {
        Client ana = new Client("Ана", Role.STUDENT);

        Job job = startJob(ana, 10_000);

        jobService.completeJob(job.getId());

        assertThat(job.getStatus())
                .isEqualTo(JobStatus.COMPLETED);

        assertThat(job.getModel().isBusy())
                .isFalse();

        assertThat(ana.getUsedTokensThisMonth())
                .isEqualTo(10_000L);

        verify(billingService, times(1))
                .charge(ana, job.getPrice());

        verify(notificationService, times(1))
                .send(ana, "Job #1 completed");

        verifyNoMoreInteractions(
                billingService,
                notificationService
        );
    }


    // ==================== Част 2. Пощенската кутия: основателно или не? ====================

    // Тикет #101
/*
   Тикет #101: НЕОСНОВАТЕЛНО - задачата остава активна и моделът е зает,
   но токени не са изразходвани и имейл не е изпратен.
 */

    @Test
    void shouldKeepJobRunningWhenPaymentIsDeclined() {
        Client ana = spy(new Client("Ана", Role.STUDENT));

        Job job = startJob(ana, 10_000);

        doThrow(new PaymentDeclinedException("Card declined"))
                .when(billingService)
                .charge(ana, job.getPrice());

        assertThatThrownBy(() ->
                jobService.completeJob(job.getId()))
                .isInstanceOf(ModelRentException.class)
                .hasMessage("Payment declined");

        assertThat(job.getStatus())
                .isEqualTo(JobStatus.RUNNING);

        assertThat(job.getModel().isBusy())
                .isTrue();

        assertThat(ana.getUsedTokensThisMonth())
                .isZero();

        verify(ana, never())
                .addUsedTokens(anyLong());

        verify(billingService, times(1))
                .charge(ana, job.getPrice());

        verifyNoInteractions(notificationService);
    }
    // Тикет #102
// Тикет #102: НЕОСНОВАТЕЛНО - задачата струва 0.00 и системата не прави опит за плащане.

    @Test
    void shouldNotChargeForFreeJob() {
        Client maria = new Client("Мария", Role.PHD);

        Job job = startJob(maria, 1);

        assertThat(job.getPrice())
                .isEqualByComparingTo("0.00");

        jobService.completeJob(job.getId());

        verifyNoInteractions(billingService);

        assertThat(job.getStatus())
                .isEqualTo(JobStatus.COMPLETED);

        verify(notificationService, times(1))
                .send(maria, "Job #1 completed");
    }
    // Тикет #103
// Тикет #103: НЕОСНОВАТЕЛНО - задачата е приключена и клиентът е таксуван правилно въпреки неуспешния имейл.

    @Test
    void shouldCompleteJobWhenEmailFails() {
        Client georgi = new Client("Георги", Role.PARTNER);

        Job job = startJob(georgi, 10_000);

        doThrow(new RuntimeException("Email server error"))
                .when(notificationService)
                .send(georgi, "Job #1 completed");

        assertThatCode(() ->
                jobService.completeJob(job.getId()))
                .doesNotThrowAnyException();

        assertThat(job.getStatus())
                .isEqualTo(JobStatus.COMPLETED);

        assertThat(job.getModel().isBusy())
                .isFalse();

        assertThat(georgi.getUsedTokensThisMonth())
                .isEqualTo(10_000L);

        verify(billingService, times(1))
                .charge(georgi, job.getPrice());

        verify(notificationService, times(1))
                .send(georgi, "Job #1 completed");
    }
    // Тикет #104
// Тикет #104: НЕОСНОВАТЕЛНО - има два опита за плащане, но само едно успешно плащане и еднократно отчитане на токените.

    @Test
    void shouldAllowRetryAfterDeclinedPayment() {
        Client ana = spy(new Client("Ана", Role.STUDENT));

        Job job = startJob(ana, 10_000);

        doThrow(new PaymentDeclinedException("Card declined"))
                .doNothing()
                .when(billingService)
                .charge(ana, job.getPrice());

        // Първи опит

        assertThatThrownBy(() ->
                jobService.completeJob(job.getId()))
                .isInstanceOf(ModelRentException.class)
                .hasMessage("Payment declined");

        assertThat(job.getStatus())
                .isEqualTo(JobStatus.RUNNING);

        assertThat(job.getModel().isBusy())
                .isTrue();

        assertThat(ana.getUsedTokensThisMonth())
                .isZero();

        verify(ana, never())
                .addUsedTokens(anyLong());

        verify(billingService, times(1))
                .charge(ana, job.getPrice());

        verifyNoInteractions(notificationService);

        // Втори опит

        jobService.completeJob(job.getId());

        assertThat(job.getStatus())
                .isEqualTo(JobStatus.COMPLETED);

        assertThat(job.getModel().isBusy())
                .isFalse();

        assertThat(ana.getUsedTokensThisMonth())
                .isEqualTo(10_000L);

        verify(billingService, times(2))
                .charge(ana, job.getPrice());

        verify(ana, times(1))
                .addUsedTokens(10_000L);

        verify(notificationService, times(1))
                .send(ana, "Job #1 completed");

        verifyNoMoreInteractions(
                billingService,
                notificationService
        );
    }
    // Тикет #105
    // Тикет #105: ОСНОВАТЕЛНО - безплатната задача действително увеличава изразходваните токени на Мария с един.

    @Test
    void shouldCountTokensForFreeJob() {
        Client maria = new Client("Мария", Role.PHD);

        Job job = startJob(maria, 1);

        assertThat(job.getPrice())
                .isEqualByComparingTo("0.00");

        assertThat(maria.getUsedTokensThisMonth())
                .isZero();

        jobService.completeJob(job.getId());

        assertThat(job.getStatus())
                .isEqualTo(JobStatus.COMPLETED);

        assertThat(maria.getUsedTokensThisMonth())
                .isEqualTo(1L);

        verifyNoInteractions(billingService);
    }

}
