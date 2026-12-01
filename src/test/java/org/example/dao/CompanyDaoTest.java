package org.example.dao;

import jakarta.validation.*;
import org.example.configuration.SessionFactoryUtil;
import org.example.entity.Company;
import org.h2.tools.Server;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CompanyDaoTest {

    private static SessionFactory sessionFactory;
    private static Server webServer;

    @BeforeAll
    static void setup() throws java.sql.SQLException {
        sessionFactory = SessionFactoryUtil.getSessionFactory();
        webServer = org.h2.tools.Server
                .createWebServer("-web", "-webAllowOthers", "-webPort", "8082")
                .start();
        System.out.println("H2 console: " + webServer.getURL());
    }

    @BeforeEach
    void initTests() {
        sessionFactory.getSchemaManager().truncateMappedObjects();
    }

    @AfterEach
    void endTests() {
        sessionFactory.getSchemaManager().truncateMappedObjects();
    }

    @AfterAll
    static void close() {
        webServer.stop();
        sessionFactory.close();
    }

    @Test
    public void givenCompany_whenSave_thenGetOk() throws Exception {
        Company company = Company.builder()
                .name("Name")
                .initialCapital(BigDecimal.valueOf(8000))
                .foundationDate(LocalDate.of(2002, 6, 6))
                .build();

        CompanyDao.createCompany(company);

        try (Session session = sessionFactory.openSession()) {
            Company found = session.find(Company.class, company.getId());
            assertEquals("Name", found.getName());
            assertEquals(new BigDecimal("8000.00"), found.getInitialCapital());
            assertEquals(LocalDate.of(2002, 6, 6), found.getFoundationDate());
        }

        org.h2.tools.Server.openBrowser("http://localhost:8082");
        try {
            Thread.sleep(300_000);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public void whenNameStartsWithSmallLetter_thenConstraintViolationEx() throws Exception {
        Company company = Company.builder()
                .name("name")
                .build();
        assertThrows(ConstraintViolationException.class, () -> CompanyDao.createCompany(company));
        org.h2.tools.Server.openBrowser("http://localhost:8082");
        try {
            Thread.sleep(300_000);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    private List<String> validate(Company company) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            return validator.validate(company)
                    .stream()
                    .map(ConstraintViolation::getMessage)
                    .collect(Collectors.toList());
        }
    }

    @Test
    public void whenInvalidCompanyNameStartsWithSmallLetter_thenAssertConstraintViolation() {
        Company company = Company.builder()
                .name("name")
                .build();

        assertThrows(ConstraintViolationException.class, () -> CompanyDao.createCompany(company));
    }

    @Test
    public void whenInvalidCompanyName_thenAssertConstraintViolations() {
        Company company = Company.builder()
                .name("Company")
                .build();

        List<String> messages = validate(company);

        assertEquals(1, messages.size());
        assertEquals("The name is not valid!", messages.getFirst());
    }

    @Test
    public void whenInvalidCompanyInitialCapital_thenAssertConstraintViolations() {
        Company company = Company.builder()
                .name("Name")
                .initialCapital(BigDecimal.valueOf(10500))
                .build();

        List<String> messages = validate(company);

        assertEquals(1, messages.size());
        assertEquals("Initial capital has to be less than or equal to 10000.00", messages.getFirst());
    }

    @Test
    public void givenCompanies_whenFindByInitialCapitalBetween_thenOnlyCompaniesInsideRange() {
        persistCompany("Below", "6000.00");
        persistCompany("Inside", "7500.00");
        persistCompany("Above", "9000.00");

        List<Company> companies = CompanyDao.companiesFindByInitialCapitalBetween(7000, 8000);

        assertIterableEquals(
                List.of("Inside"),
                companies.stream().map(Company::getName).sorted().toList()
        );
    }

    @Test
    public void givenCompanies_whenFindByInitialCapitalBetween_thenBoundsAreInclusive() {
        persistCompany("Low", "6000.00");
        persistCompany("High", "9000.00");
        persistCompany("Outside", "9500.00");

        List<Company> companies = CompanyDao.companiesFindByInitialCapitalBetween(6000, 9000);

        assertIterableEquals(
                List.of("High", "Low"),
                companies.stream().map(Company::getName).sorted().toList()
        );
    }

    @Test
    public void givenCompanies_whenFindByInitialCapitalBetweenMatchesNone_thenEmptyList() {
        persistCompany("Alpha", "6000.00");
        persistCompany("Beta", "7000.00");

        List<Company> companies = CompanyDao.companiesFindByInitialCapitalBetween(8000, 9000);

        assertEquals(0, companies.size());
    }

    private void persistCompany(String name, String initialCapital) {
        Company company = Company.builder()
                .name(name)
                .initialCapital(new BigDecimal(initialCapital))
                .foundationDate(LocalDate.of(2002, 6, 6))
                .build();
        try (Session session = sessionFactory.openSession()) {
            Transaction transaction = session.beginTransaction();
            session.persist(company);
            transaction.commit();
        }
    }

}