package ca.mcgill.ecse321.sportcenter.config;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import ca.mcgill.ecse321.sportcenter.model.Activity.ClassCategory;
import ca.mcgill.ecse321.sportcenter.model.Customer;
import ca.mcgill.ecse321.sportcenter.model.Instructor;
import ca.mcgill.ecse321.sportcenter.model.ScheduledActivity;
import ca.mcgill.ecse321.sportcenter.service.AccountManagementService;
import ca.mcgill.ecse321.sportcenter.service.ActivityManagementService;
import ca.mcgill.ecse321.sportcenter.service.RegistrationManagementService;
import ca.mcgill.ecse321.sportcenter.service.ScheduledActivityManagementService;

/**
 * Fills an empty database with a season of demo data so the admin, coach and
 * customer pages show real rows instead of empty tables.
 *
 * Runs only with the "demo" profile and only when no account exists yet, so it
 * is safe to restart the application as often as you like:
 *
 *   ./gradlew bootRun --args='--spring.profiles.active=demo'
 *
 * Every record goes through the service layer, so the seeded data obeys the
 * same business rules as data entered through the UI.
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(DemoDataSeeder.class);

    private static final String PASSWORD = "Password123";

    private final AccountManagementService accountService;
    private final ActivityManagementService activityService;
    private final ScheduledActivityManagementService scheduledActivityService;
    private final RegistrationManagementService registrationService;

    public DemoDataSeeder(AccountManagementService accountService,
            ActivityManagementService activityService,
            ScheduledActivityManagementService scheduledActivityService,
            RegistrationManagementService registrationService) {
        this.accountService = accountService;
        this.activityService = activityService;
        this.scheduledActivityService = scheduledActivityService;
        this.registrationService = registrationService;
    }

    @Override
    public void run(String... args) {
        if (!accountService.getAllAccounts().isEmpty()) {
            logger.info("Demo seeder skipped: the database already holds {} accounts.", accountService.getAllAccounts().size());
            return;
        }

        logger.info("Demo seeder starting: empty database detected.");

        try {
            accountService.createOwner();
            List<Instructor> approvedInstructors = seedInstructors();
            List<Customer> customers = seedCustomers();
            seedActivities();
            List<ScheduledActivity> sessions = seedSchedule(approvedInstructors);
            int registrations = seedRegistrations(sessions, customers);

            logger.info("Demo seeder finished: {} instructors, {} customers, {} activities, {} scheduled activities, {} registrations.",
                    approvedInstructors.size(), customers.size(), activityService.getActivities().size(), sessions.size(), registrations);
            logger.info("Log in as owner/owner, or as any seeded account with password {}", PASSWORD);
        } catch (RuntimeException e) {
            // A seed failure must not stop the application from starting.
            logger.error("Demo seeder stopped part-way: {}", e.getMessage(), e);
        }
    }

    /** Three active instructors plus one pending, so the approval screen has work to do. */
    private List<Instructor> seedInstructors() {
        String[][] people = {
                { "marta.kowalski", "Strength and conditioning. Eight years coaching, ex-competitive lifter.", "https://example.com/coaches/marta.png" },
                { "yanis.brahim", "Cardio and boxing conditioning. Amateur boxing background.", "https://example.com/coaches/yanis.png" },
                { "sophie.gauthier", "Yoga, Pilates and injury-friendly mobility work.", "https://example.com/coaches/sophie.png" },
        };

        List<Instructor> approved = new ArrayList<>();
        for (String[] person : people) {
            accountService.createAccount(person[0], PASSWORD);
            accountService.createInstructor(person[0], person[1], person[2]);
            approved.add(accountService.approveInstructor(person[0]));
        }

        accountService.createAccount("daniel.moreau", PASSWORD);
        accountService.createInstructor("daniel.moreau",
                "Certified spin instructor, joining the team this term.", "https://example.com/coaches/daniel.png");
        // left Pending on purpose
        return approved;
    }

    private List<Customer> seedCustomers() {
        String[] usernames = {
                "alex.tremblay", "samira.haddad", "lucas.bernard", "emilie.roy", "noah.patel",
                "chloe.gagnon", "omar.aziz", "jade.lefebvre", "felix.caron", "ines.morel",
                "theo.bergeron", "maya.singh",
        };
        List<Customer> customers = new ArrayList<>();
        for (String username : usernames) {
            accountService.createAccount(username, PASSWORD);
            customers.add(accountService.createCustomer(username));
        }
        return customers;
    }

    /** Eight approved activities across the three categories, plus one left unapproved. */
    private void seedActivities() {
        createAndApprove("Spinning", "Indoor cycling intervals on stationary bikes.", ClassCategory.Cardio);
        createAndApprove("Boxing Conditioning", "Bag work, footwork and conditioning rounds.", ClassCategory.Cardio);
        createAndApprove("Zumba", "Dance-based cardio with a lot of dubious footwork.", ClassCategory.Cardio);

        createAndApprove("Barbell Basics", "Squat, bench and deadlift technique at light load.", ClassCategory.Strength);
        createAndApprove("Kettlebell Circuits", "Swings, cleans and carries in short circuits.", ClassCategory.Strength);
        createAndApprove("Circuit Training", "Six stations, forty seconds each, three rounds.", ClassCategory.Strength);

        createAndApprove("Morning Yoga", "Slow vinyasa for people who sat down all week.", ClassCategory.Stretch);
        createAndApprove("Pilates Mat", "Core stability work, mats only, no equipment.", ClassCategory.Stretch);
        createAndApprove("Mobility and Recovery", "Guided mobility for hips, shoulders and ankles.", ClassCategory.Stretch);

        // created but never approved, so the owner's approval queue is not empty
        activityService.createActivity("Sunrise Run Club",
                "Outdoor 5k group run, proposed for the spring schedule.", ClassCategory.Cardio);
    }

    private void createAndApprove(String name, String description, ClassCategory category) {
        activityService.createActivity(name, description, category);
        activityService.approveActivity(name);
    }

    /**
     * Five days of sessions, three per day. Slots never overlap, because the schedule
     * service rejects a new session that shares any minute with an existing one.
     */
    private List<ScheduledActivity> seedSchedule(List<Instructor> instructors) {
        String[] activityNames = {
                "Spinning", "Barbell Basics", "Morning Yoga",
                "Boxing Conditioning", "Kettlebell Circuits", "Pilates Mat",
                "Zumba", "Circuit Training", "Mobility and Recovery",
                "Spinning", "Barbell Basics", "Pilates Mat",
                "Boxing Conditioning", "Kettlebell Circuits", "Morning Yoga",
        };
        int[] capacities = { 12, 10, 9, 12, 10, 9, 12, 10, 9, 12, 10, 9, 12, 10, 9 };
        LocalTime[][] slots = {
                { LocalTime.of(9, 0), LocalTime.of(10, 0) },
                { LocalTime.of(11, 0), LocalTime.of(12, 0) },
                { LocalTime.of(16, 0), LocalTime.of(17, 30) },
        };

        List<ScheduledActivity> created = new ArrayList<>();
        int index = 0;
        for (int day = 1; day <= 5; day++) {
            LocalDate date = LocalDate.now().plusDays(day);
            for (LocalTime[] slot : slots) {
                Instructor instructor = instructors.get(index % instructors.size());
                created.add(scheduledActivityService.createScheduledActivity(
                        date, slot[0], slot[1],
                        instructor.getAccountRoleId(),
                        activityNames[index],
                        capacities[index]));
                index++;
            }
        }
        return created;
    }

    /**
     * Uneven registration counts, with two sessions filled to capacity so the "class is full"
     * rule is visible in the UI without anyone having to click a dozen times.
     */
    private int seedRegistrations(List<ScheduledActivity> sessions, List<Customer> customers) {
        int[] wanted = { 12, 3, 5, 8, 6, 7, 12, 2, 4, 6, 5, 7, 9, 5, 7 };
        int count = 0;
        for (int s = 0; s < sessions.size(); s++) {
            ScheduledActivity session = sessions.get(s);
            int seats = Math.min(wanted[s], Math.min(session.getCapacity(), customers.size()));
            for (int i = 0; i < seats; i++) {
                Customer customer = customers.get((s * 3 + i) % customers.size());
                registrationService.createRegistration(customer.getAccountRoleId(), session.getScheduledActivityId());
                count++;
            }
        }
        return count;
    }
}
