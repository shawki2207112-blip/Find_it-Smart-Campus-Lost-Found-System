package com.findit.config;

import com.findit.auth.AuthService;
import com.findit.auth.RegisterRequest;
import com.findit.category.CategoryRepository;
import com.findit.claim.ClaimRequest;
import com.findit.claim.ClaimResponse;
import com.findit.claim.ClaimService;
import com.findit.item.ItemRequest;
import com.findit.item.ItemService;
import com.findit.item.ItemType;
import com.findit.user.Role;
import com.findit.user.RoleName;
import com.findit.user.RoleRepository;
import com.findit.user.User;
import com.findit.user.UserRepository;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Optional demo data for local runs and presentations. It only exists when {@code findit.seed.demo=true}
 * (environment variable FINDIT_SEED_DEMO=true) and runs once the application is ready, after the roles, categories
 * and admin account have been seeded by {@link DataInitializer}.
 *
 * <p>Everything is created through the normal services (registration, item creation with matching, claims), so
 * matches, notifications and status history look exactly like real usage. If the demo students already exist the
 * seeder does nothing, so restarting the application never duplicates data.
 */
@Component
@ConditionalOnProperty(name = "findit.seed.demo", havingValue = "true")
public class DemoDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    static final String STUDENT_PASSWORD = "Student@123";
    static final String SECURITY_PASSWORD = "Security@123";
    static final String SECURITY_EMAIL = "security@findit.test";

    private static final String RAHIM = "rahim@findit.test";
    private static final String NUSRAT = "nusrat@findit.test";
    private static final String TANIA = "tania@findit.test";
    private static final String KARIM = "karim@findit.test";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CategoryRepository categoryRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final ItemService itemService;
    private final ClaimService claimService;

    public DemoDataSeeder(UserRepository userRepository, RoleRepository roleRepository,
                          CategoryRepository categoryRepository, PasswordEncoder passwordEncoder,
                          AuthService authService, ItemService itemService, ClaimService claimService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.categoryRepository = categoryRepository;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.itemService = itemService;
        this.claimService = claimService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seed() {
        if (userRepository.existsByEmail(RAHIM)) {
            log.info("Demo data already present; skipping demo seeding");
            return;
        }
        try {
            createUsers();
            createItemsAndClaims();
            log.info("Demo data created. Students: rahim/nusrat/tania/karim@findit.test ({}), security: {} ({})",
                    STUDENT_PASSWORD, SECURITY_EMAIL, SECURITY_PASSWORD);
        } catch (RuntimeException e) {
            log.warn("Demo seeding stopped early: {}", e.getMessage(), e);
        }
    }

    private void createUsers() {
        register("Rahim Uddin", RAHIM);
        register("Nusrat Jahan", NUSRAT);
        register("Tania Akter", TANIA);
        register("Karim Hasan", KARIM);

        Role securityRole = roleRepository.findByName(RoleName.ROLE_SECURITY_STAFF).orElseThrow();
        User security = new User("Campus Security", SECURITY_EMAIL, passwordEncoder.encode(SECURITY_PASSWORD));
        security.setRoles(new HashSet<>(List.of(securityRole)));
        userRepository.save(security);
    }

    private void register(String fullName, String email) {
        authService.register(new RegisterRequest(fullName, email, STUDENT_PASSWORD));
    }

    private void createItemsAndClaims() {
        User rahim = user(RAHIM);
        User nusrat = user(NUSRAT);
        User tania = user(TANIA);
        User karim = user(KARIM);
        User security = user(SECURITY_EMAIL);

        // Matching pairs share category, location, keywords and a close date, so the matcher links them.

        // Pair 1: laptop bag. The match suggestion stays open.
        item(nusrat, ItemType.LOST, "Black Dell laptop bag",
                "Black laptop bag with a Dell logo, contains notebooks and a charger", "Bags", "Library second floor", 3);
        item(rahim, ItemType.FOUND, "Black laptop bag found",
                "Found a black Dell laptop bag with notebooks and a charger near the reading tables",
                "Bags", "Library second floor", 2);

        // Pair 2: phone. Claimed, approved and handed back (final state RETURNED).
        item(karim, ItemType.LOST, "Samsung Galaxy phone",
                "Samsung Galaxy phone with a blue case and a cracked screen protector", "Electronics", "Cafeteria", 4);
        Long phoneFound = item(tania, ItemType.FOUND, "Samsung phone found near cafeteria",
                "Found a Samsung Galaxy phone with a blue case and cracked screen protector on a cafeteria table",
                "Electronics", "Cafeteria", 3);

        // Pair 3: ID card. The claim stays PENDING for the security review page.
        item(tania, ItemType.LOST, "Student ID card",
                "University student ID card with a red lanyard, name Tania", "ID/Cards", "Admin Building", 5);
        Long idFound = item(rahim, ItemType.FOUND, "ID card found at admin building",
                "Found a university student ID card with a red lanyard near the admin building entrance",
                "ID/Cards", "Admin Building", 4);

        // Pair 4: textbook. The claim is approved (VERIFIED), waiting for handover.
        item(nusrat, ItemType.LOST, "Physics textbook Halliday",
                "Physics textbook by Halliday with yellow highlights and a torn cover", "Books", "Room 305", 7);
        Long bookFound = item(karim, ItemType.FOUND, "Physics textbook found in room 305",
                "Found a Halliday physics textbook with yellow highlights and torn cover left on a bench",
                "Books", "Room 305", 6);

        // Items without a counterpart, so the search page has some variety.
        item(rahim, ItemType.LOST, "Blue water bottle", "Blue steel water bottle with stickers",
                "Accessories", "Gym", 2);
        item(nusrat, ItemType.FOUND, "Keys with red keychain", "Set of three keys on a red keychain",
                "Keys", "Parking lot", 1);
        item(tania, ItemType.LOST, "Grey hoodie", "Grey zip hoodie, size medium, university logo",
                "Clothing", "Football field", 3);

        ClaimResponse phoneClaim = claimService.submit(new ClaimRequest(phoneFound,
                "It is my phone. Blue case, cracked screen protector and a mountain photo as wallpaper."), karim);
        claimService.approve(phoneClaim.id(), security);
        claimService.markReturned(phoneClaim.id(), security);

        claimService.submit(new ClaimRequest(idFound,
                "My student ID card, red lanyard, my name is printed on the front."), tania);

        ClaimResponse bookClaim = claimService.submit(new ClaimRequest(bookFound,
                "My Halliday physics book, yellow highlights in chapter 4 and the cover is torn at the corner."),
                nusrat);
        claimService.approve(bookClaim.id(), security);
    }

    private Long item(User owner, ItemType type, String title, String description, String category,
                      String location, int daysAgo) {
        Long categoryId = categoryRepository.findByNameIgnoreCase(category).orElseThrow().getId();
        ItemRequest request = new ItemRequest(type, title, description, categoryId, location,
                LocalDate.now().minusDays(daysAgo), null);
        return itemService.create(request, owner).id();
    }

    private User user(String email) {
        return userRepository.findByEmail(email).orElseThrow();
    }
}
