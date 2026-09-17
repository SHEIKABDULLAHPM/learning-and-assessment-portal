package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Configuration
@Profile("dev")
public class SampleDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(SampleDataSeeder.class);

    @Bean
    public CommandLineRunner seedSampleData(
            UserRepository userRepository,
            CourseRepository courseRepository,
            CourseLevelRepository courseLevelRepository,
            AssessmentCategoryRepository categoryRepository,
            AssessmentTypeRepository typeRepository,
            AssessmentRepository assessmentRepository) {
        
        return args -> {
            log.info("Starting sample data seeding process...");
            
            // 1. Fetch Instructor
            User instructor = userRepository.findByEmail("instructor@example.com").orElse(null);
            if (instructor == null) {
                log.warn("Instructor not found. Cannot seed sample data. Ensure DataInitializer runs first.");
                return;
            }

            // 2. Check if data already exists to prevent duplication
            if (courseRepository.count() >= 20) {
                log.info("Sample courses already seem to exist. Skipping sample data seeder.");
                return;
            }

            // 3. Create Assessment Categories
            AssessmentCategory progCat = createCategoryIfAbsent(categoryRepository, "Programming", "Coding assessments in various languages");
            AssessmentCategory mcqCat = createCategoryIfAbsent(categoryRepository, "MCQs", "Multiple choice questions");
            AssessmentCategory linuxCat = createCategoryIfAbsent(categoryRepository, "Linux", "Linux script-based assessments");

            // 4. Create Assessment Types
            AssessmentType typeC = createTypeIfAbsent(typeRepository, progCat, "C Programming", "c");
            AssessmentType typeCpp = createTypeIfAbsent(typeRepository, progCat, "C++ Programming", "cpp");
            AssessmentType typeJava = createTypeIfAbsent(typeRepository, progCat, "Java Programming", "java");
            AssessmentType typePython = createTypeIfAbsent(typeRepository, progCat, "Python Programming", "python3");
            AssessmentType typeJs = createTypeIfAbsent(typeRepository, progCat, "JavaScript Programming", "javascript");
            
            AssessmentType typeMcq = createTypeIfAbsent(typeRepository, mcqCat, "Standard MCQ", "mcq");
            AssessmentType typeLinux = createTypeIfAbsent(typeRepository, linuxCat, "Linux Scripting", "bash,sh");

            List<AssessmentType> allTypes = List.of(typeC, typeCpp, typeJava, typePython, typeJs, typeMcq, typeLinux);
            Random random = new Random(42); // fixed seed for reproducibility

            // 5. Generate 20 Courses
            String[] courseTopics = {
                "Data Structures and Algorithms", "Web Development Bootcamp", "Machine Learning Basics",
                "Advanced Java Concepts", "Python for Data Science", "Operating Systems Internals",
                "Computer Networks", "Database Management Systems", "Cloud Computing with AWS",
                "Cybersecurity Fundamentals", "Software Engineering Principles", "Mobile App Development",
                "Game Development with Unity", "Artificial Intelligence", "Blockchain and Cryptography",
                "DevOps and CI/CD", "Linux System Administration", "Frontend Frameworks (React/Vue)",
                "Backend Architecture", "Full Stack Engineering"
            };

            for (int i = 0; i < 20; i++) {
                String title = courseTopics[i % courseTopics.length] + " " + (i >= courseTopics.length ? "(Part 2)" : "");
                
                Course course = new Course();
                course.setTitle(title);
                course.setDescription("A comprehensive course on " + title);
                course.setCategory(progCat.getName());
                course.setInstructor(instructor);
                if (title.toLowerCase().contains("backend architecture")) {
                    course.setThumbnail("/courses/backend-architecture.svg");
                }
                course.setCreatedAt(LocalDateTime.now().minusDays(random.nextInt(30)));
                course = courseRepository.save(course);

                // 6. Generate up to 5 Levels for each Course
                int numLevels = 3 + random.nextInt(3); // 3 to 5 levels
                for (int lvl = 1; lvl <= numLevels; lvl++) {
                    CourseLevel level = new CourseLevel();
                    level.setCourse(course);
                    level.setLevelNumber(lvl);
                    level.setTitle("Level " + lvl + " - " + title);
                    level.setDescription("Master the concepts of level " + lvl);
                    level.setStatus(CourseLevel.LevelStatus.PUBLISHED);
                    level.setPassMarks(60);
                    level.setQuizPassPercent(60.0);
                    level.setCreatedAt(LocalDateTime.now().minusDays(random.nextInt(20)));
                    level = courseLevelRepository.save(level);

                    // 7. Attach 1-2 Assessments per Level
                    int numAssessments = 1 + random.nextInt(2);
                    for (int a = 0; a < numAssessments; a++) {
                        AssessmentType randomType = allTypes.get(random.nextInt(allTypes.size()));
                        
                        Assessment assessment = new Assessment();
                        assessment.setTitle("Assessment " + (a + 1) + " for Level " + lvl);
                        assessment.setDescription("Test your knowledge on " + randomType.getName());
                        assessment.setCourse(course);
                        assessment.setLevel(level);
                        assessment.setInstructor(instructor);
                        assessment.setCategory(randomType.getCategory());
                        assessment.setType(randomType);
                        assessment.setAllowedCompilers(randomType.getAllowedCompilers());
                        
                        assessment.setScheduledAt(LocalDateTime.now().minusDays(random.nextInt(10)).plusHours(random.nextInt(24)));
                        assessment.setDurationMinutes(30 + random.nextInt(90));
                        assessment.setStatus(Assessment.AssessmentStatus.PUBLISHED);
                        
                        assessment.setPassMarks(100);
                        assessment.setNegativeMarking(0.0);
                        assessment.setResultVisibility(Assessment.ResultVisibility.IMMEDIATE);
                        assessment.setShowProctoringInfo(true);
                        assessment.setShowDetailedResult(true);
                        
                        assessmentRepository.save(assessment);
                    }
                }
            }
            
            log.info("Successfully seeded 20 sample courses with levels and assessments.");
        };
    }

    private AssessmentCategory createCategoryIfAbsent(AssessmentCategoryRepository repo, String name, String description) {
        return repo.findByName(name).orElseGet(() -> {
            AssessmentCategory cat = new AssessmentCategory();
            cat.setName(name);
            cat.setDescription(description);
            cat.setEnabled(true);
            return repo.save(cat);
        });
    }

    private AssessmentType createTypeIfAbsent(AssessmentTypeRepository repo, AssessmentCategory category, String name, String compilers) {
        // Simple linear search as we only have a few types
        return repo.findAll().stream()
                .filter(t -> t.getName().equals(name) && t.getCategory().getCategoryId().equals(category.getCategoryId()))
                .findFirst()
                .orElseGet(() -> {
                    AssessmentType type = new AssessmentType();
                    type.setCategory(category);
                    type.setName(name);
                    type.setDescription("Assessments for " + name);
                    type.setEnabled(true);
                    type.setAllowedCompilers(compilers);
                    return repo.save(type);
                });
    }
}
