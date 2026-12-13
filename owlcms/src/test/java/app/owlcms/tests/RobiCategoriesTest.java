/*******************************************************************************
 * Copyright © 2009-present Jean-François Lamy
 *
 * Licensed under the Non-Profit Open Software License version 3.0  ("NPOSL-3.0")
 * License text at https://opensource.org/licenses/NPOSL-3.0
 *******************************************************************************/
package app.owlcms.tests;

import static org.junit.Assert.assertEquals;

import java.time.LocalDate;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import app.owlcms.data.athlete.Athlete;
import app.owlcms.data.athlete.Gender;
import app.owlcms.data.category.Category;
import app.owlcms.data.category.RobiCategories;
import app.owlcms.data.config.Config;
import app.owlcms.data.jpa.JPAService;
import app.owlcms.init.OwlcmsSession;

public class RobiCategoriesTest {

    @BeforeClass
    public static void setupTests() {
        TestStartup.init();
        JPAService.init(true, true);
        Config.initConfig();
        TestData.insertInitialData(5, true);
    }

    @AfterClass
    public static void tearDownTests() {
        JPAService.close();
    }

    @Before
    public void setupTest() {
        OwlcmsSession.withFop(fop -> fop.testBefore());
    }

    @Test
    public void testInside() {
        Athlete a = new Athlete();
        a.setBodyWeight(57.2D);
        a.setGender(Gender.M);
        Category cat = RobiCategories.findRobiCategory(a);
        assertEquals("M60", cat.getComputedCode());
    }

    @Test
    public void testNotWeighed() {
        Athlete a = new Athlete();
        a.setBodyWeight(null);
        a.setGender(Gender.M);
        a.setYearOfBirth(LocalDate.now().getYear() - 17);
        Category cat = RobiCategories.findRobiCategory(a);
        assertEquals(null, cat);
    }

    @Test
    public void testOutside() {
        Athlete a = new Athlete();
        a.setBodyWeight(50.2D);
        a.setGender(Gender.M);
        Category cat = RobiCategories.findRobiCategory(a);
        assertEquals("M60", cat.getComputedCode());
    }

    @Test
    public void testTooYoung() {
        Athlete a = new Athlete();
        a.setBodyWeight(null);
        a.setGender(Gender.M);
        a.setYearOfBirth(LocalDate.now().getYear() - 10);
        Category cat = RobiCategories.findRobiCategory(a);
        assertEquals(null, cat);
    }

    @Test
    public void testYoung() {
        Athlete a = new Athlete();
        a.setBodyWeight(48.2D);
        a.setGender(Gender.M);
        a.setYearOfBirth(LocalDate.now().getYear() - 17);
        Category cat = RobiCategories.findRobiCategory(a);
        assertEquals("M55", cat.getComputedCode());
        assertEquals(Integer.valueOf(247), cat.getWrYth());
    }

    @Test
    public void testJuniorAndSeniorUseNewCategoriesAndRecords() {
        Athlete junior = new Athlete();
        junior.setBodyWeight(72.0D);
        junior.setGender(Gender.M);
        junior.setYearOfBirth(LocalDate.now().getYear() - 18);
        Category juniorCategory = RobiCategories.findRobiCategory(junior);
        assertEquals("M75", juniorCategory.getComputedCode());
        assertEquals(Integer.valueOf(340), juniorCategory.getWrJr());

        Athlete senior = new Athlete();
        senior.setBodyWeight(72.0D);
        senior.setGender(Gender.M);
        senior.setYearOfBirth(LocalDate.now().getYear() - 21);
        Category seniorCategory = RobiCategories.findRobiCategory(senior);
        assertEquals("M75", seniorCategory.getComputedCode());
        assertEquals(Integer.valueOf(366), seniorCategory.getWrSr());
    }

    @Test
    public void testRecordsCanBeReadFromOneSheetInAnyOrder() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("All Records");
            Row header = sheet.createRow(0);
            String[] headings = {
                    "Record", "Lift", "bwUpper", "M/F", "AgeGroup", "RecordName", "Federation", "bwLow"
            };
            for (int i = 0; i < headings.length; i++) {
                header.createCell(i).setCellValue(headings[i]);
            }
            addRecordRow(sheet, 307, "SR", "M", 0, "60");
            addRecordRow(sheet, 290, "JR", "M", 0, "60");
            addRecordRow(sheet, 247, "Youth", "M", 0, "55");

            Map<String, Category> categories = RobiCategories.createCategoryTemplates(workbook);
            Category juniorSenior = categories.values().stream()
                    .filter(category -> category.getMaximumWeight() == 60.0D)
                    .findFirst()
                    .orElseThrow();
            Category youth = categories.values().stream()
                    .filter(category -> category.getMaximumWeight() == 55.0D)
                    .findFirst()
                    .orElseThrow();

            assertEquals(Integer.valueOf(307), juniorSenior.getWrSr());
            assertEquals(Integer.valueOf(290), juniorSenior.getWrJr());
            assertEquals(Integer.valueOf(247), youth.getWrYth());
        }
    }

    @Test
    public void testFindCorrectRobiCategoryForLowerYouthAthletes() {
        Athlete youthFemaleAthlete = new Athlete();
        youthFemaleAthlete.setBodyWeight(40.0D);
        youthFemaleAthlete.setYearOfBirth(LocalDate.now().getYear() - 12);
        youthFemaleAthlete.setGender(Gender.F);
        assertEquals("F45", RobiCategories.findRobiCategory(youthFemaleAthlete).getComputedCode());

        Athlete youthMaleAthlete = new Athlete();
        youthMaleAthlete.setBodyWeight(40.0D);
        youthMaleAthlete.setYearOfBirth(LocalDate.now().getYear() - 12);
        youthMaleAthlete.setGender(Gender.M);
        assertEquals("M55", RobiCategories.findRobiCategory(youthMaleAthlete).getComputedCode());
    }

    private void addRecordRow(Sheet sheet, int record, String ageGroup, String gender, double lower, String upper) {
        Row row = sheet.createRow(sheet.getLastRowNum() + 1);
        row.createCell(0).setCellValue(record);
        row.createCell(1).setCellValue("Total");
        row.createCell(2).setCellValue(upper);
        row.createCell(3).setCellValue(gender);
        row.createCell(4).setCellValue(ageGroup);
        row.createCell(5).setCellValue("World");
        row.createCell(6).setCellValue("IWF");
        row.createCell(7).setCellValue(lower);
    }

}
