package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.QuizResultResponse;
import com.miniprojects.learnandassessportal.dto.QuizSubmissionRequest;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.Question;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.model.QuizAttemptQuestion;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptQuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
@RequiredArgsConstructor
public class QuizService {
    private static final Random RANDOM = new Random();

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final ModuleRepository moduleRepository;
    private final CourseLevelRepository courseLevelRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final QuizAttemptQuestionRepository quizAttemptQuestionRepository;
    private final UserRepository userRepository;
    private final AuthorizationPolicyService authorizationPolicyService;

    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Quiz saveQuiz(Integer moduleId, Quiz quiz, String instructorEmail) {
        authorizationPolicyService.assertModuleOwner(moduleId, instructorEmail);
        Module module = moduleRepository.findById(moduleId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Module not found with id: " + moduleId));

        quiz.setModule(module);

        // Propagate level from module to quiz for level-wise association
        if (module.getLevel() != null && quiz.getLevel() == null) {
            quiz.setLevel(module.getLevel());
        }

        if (quiz.getQuestions() != null) {
            for (Question q : quiz.getQuestions()) {
                q.setQuiz(quiz);
            }
        }

        // Normalize every instructor save path, including the JSON create path.
        // Uploads already clamp this value, but direct saves previously persisted
        // an unchecked value (or silently treated a value of zero as configured).
        quiz.setQuestionsPerAttempt(normalizeQuestionsPerAttempt(
                quiz.getQuestionsPerAttempt(), quiz.getQuestions()));

        return quizRepository.save(quiz);
    }

    public List<Quiz> getQuizzesByModule(Integer moduleId, String userEmail) {
        authorizationPolicyService.assertModuleAccess(moduleId, userEmail);
        User user = authorizationPolicyService.requireUser(userEmail);
        List<Quiz> quizzes = quizRepository.findByModule_ModuleId(moduleId);
        if (user.getRole() == User.Role.STUDENT) {
            return quizzes.stream()
                    .filter(q -> Boolean.TRUE.equals(q.getPublished()))
                    .map(this::sanitizeQuizForStudent)
                    .collect(java.util.stream.Collectors.toList());
        }
        return quizzes;
    }

    public Quiz getQuizById(Long quizId, String userEmail) {
        Quiz quiz = findQuiz(quizId);
        if (quiz.getModule() != null) {
            authorizationPolicyService.assertModuleAccess(quiz.getModule().getModuleId(), userEmail);
        }
        User user = authorizationPolicyService.requireUser(userEmail);
        if (user.getRole() == User.Role.STUDENT) {
            if (!Boolean.TRUE.equals(quiz.getPublished())) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found or not published");
            }
            return sanitizeQuizForStudent(quiz);
        }
        // STU-023: level quizzes (module == null) never pass through the module-access
        // gate above, so a raw quiz — questions and their correctOption included — was
        // readable by ANY instructor. Bind staff readers to the owning level/course
        // (ADMIN bypass) before returning the raw quiz.
        if (quiz.getModule() == null) {
            authorizationPolicyService.assertQuizOwner(quizId, userEmail);
        }
        return quiz;
    }

    public Quiz sanitizeQuizForStudent(Quiz quiz) {
        if (quiz == null) return null;
        Quiz copy = new Quiz();
        copy.setQuizId(quiz.getQuizId());
        copy.setTitle(quiz.getTitle());
        copy.setDescription(quiz.getDescription());
        copy.setModule(quiz.getModule());
        copy.setLevel(quiz.getLevel());
        copy.setQuestionsPerAttempt(quiz.getQuestionsPerAttempt());
        copy.setDurationMinutes(quiz.getDurationMinutes());
        copy.setPublished(quiz.getPublished());
        copy.setMarksPerQuestion(quiz.getMarksPerQuestion());
        copy.setPassingPercentage(quiz.getPassingPercentage());
        int poolSize = quiz.getQuestions() == null ? 0 : quiz.getQuestions().size();
        copy.setPoolSize(poolSize);
        // Never send the full question pool to students in quiz list/metadata.
        // Students only receive their drawn attempt questions via /start.
        copy.setQuestions(Collections.emptyList());
        return copy;
    }

    /**
     * Updates an existing quiz's title / description / Questions-Per-Attempt / Duration / Published / Marks / Passing %.
     * QPA is clamped to the pool size so it can never exceed the available questions.
     */
    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Quiz updateQuizSettings(Integer moduleId, Long quizId, String title, String description,
                                   Integer questionsPerAttempt, Integer durationMinutes,
                                   Boolean published, Integer marksPerQuestion, Double passingPercentage,
                                   String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        Quiz quiz = findQuiz(quizId);

        if (quiz.getModule() == null || !moduleId.equals(quiz.getModule().getModuleId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Quiz " + quizId + " does not belong to module " + moduleId);
        }

        if (title != null && !title.isBlank()) {
            quiz.setTitle(title.trim());
        }
        if (description != null) {
            quiz.setDescription(description.trim());
        }
        if (questionsPerAttempt != null) {
            quiz.setQuestionsPerAttempt(normalizeQuestionsPerAttempt(
                    questionsPerAttempt, quiz.getQuestions()));
        }
        if (durationMinutes != null) {
            if (durationMinutes <= 0) {
                quiz.setDurationMinutes(null);
            } else {
                quiz.setDurationMinutes(durationMinutes);
            }
        }
        if (published != null) {
            quiz.setPublished(published);
        }
        if (marksPerQuestion != null && marksPerQuestion > 0) {
            quiz.setMarksPerQuestion(marksPerQuestion);
        }
        if (passingPercentage != null && passingPercentage >= 0 && passingPercentage <= 100) {
            quiz.setPassingPercentage(passingPercentage);
        }

        return quizRepository.save(quiz);
    }

    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Quiz toggleQuizPublish(Integer moduleId, Long quizId, boolean published, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        Quiz quiz = findQuiz(quizId);

        if (quiz.getModule() == null || !moduleId.equals(quiz.getModule().getModuleId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Quiz " + quizId + " does not belong to module " + moduleId);
        }

        quiz.setPublished(published);
        return quizRepository.save(quiz);
    }

private Integer normalizeQuestionsPerAttempt(Integer requested, List<Question> questions) {
        if (requested == null || requested <= 0) {
            return null;
        }
        int poolSize = questions == null ? 0 : questions.size();
        return poolSize == 0 ? null : Math.min(requested, poolSize);
    }

    private Quiz findQuiz(Long quizId) {
        return quizRepository.findById(quizId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Quiz not found with id: " + quizId));
    }

    public Quiz getRandomizedQuizForModule(Integer moduleId, int numQuestions, String email) {
        authorizationPolicyService.assertModuleAccess(moduleId, email);
        List<Quiz> quizzes = quizRepository.findByModule_ModuleId(moduleId);
        if (quizzes.isEmpty())
            return null;

        List<Question> allQuestions = new ArrayList<>();
        for (Quiz q : quizzes) {
            if (q.getQuestions() != null) {
                allQuestions.addAll(q.getQuestions());
            }
        }

        if (allQuestions.isEmpty())
            return null;

        // Honor the instructor-configured Questions-Per-Attempt when any quiz in this
        // module sets it (largest wins for multi-quiz pools). This keeps the module-quiz
        // path consistent with the level-quiz path, which already draws exactly QPA
        // questions per attempt. Falls back to the requested numQuestions otherwise.
        int configuredQpa = quizzes.stream()
                .map(q -> q.getQuestionsPerAttempt())
                .filter(Objects::nonNull)
                .filter(v -> v > 0)
                .mapToInt(v -> v.intValue())
                .max()
                .orElse(0);
        int drawCount = configuredQpa > 0
                ? Math.min(configuredQpa, allQuestions.size())
                : Math.min(numQuestions, allQuestions.size());

        Collections.shuffle(allQuestions);
        List<Question> selectedQuestions = new ArrayList<>(allQuestions.subList(0, drawCount));

        for (Question q : selectedQuestions) {
            randomizeOptions(q, RANDOM);
        }

        // Never leak the correct-answer field to the student-facing quiz. Build
        // detached copies with correctOption nulled so the student can attempt the
        // quiz without reading the answer, and so we don't mutate managed entities.
        List<Question> safeQuestions = new ArrayList<>();
        for (Question q : selectedQuestions) {
            Question copy = new Question();
            copy.setQuestionId(q.getQuestionId());
            copy.setQuestionText(q.getQuestionText());
            copy.setCode(q.getCode());
            copy.setOptionA(q.getOptionA());
            copy.setOptionB(q.getOptionB());
            copy.setOptionC(q.getOptionC());
            copy.setOptionD(q.getOptionD());
            copy.setCorrectOption(null);
            safeQuestions.add(copy);
        }

        Quiz randomQuiz = new Quiz();
        randomQuiz.setQuizId(quizzes.get(0).getQuizId());
        randomQuiz.setTitle("Module Quiz");
        randomQuiz.setDescription("Randomized quiz from uploaded question pool");
        randomQuiz.setQuestions(safeQuestions);
        randomQuiz.setQuestionsPerAttempt(configuredQpa > 0 ? drawCount : null);
        randomQuiz.setPoolSize(allQuestions.size());

        return randomQuiz;
    }

    private void randomizeOptions(Question question, Random random) {
        String correctKey = resolveAnswerToOptionKey(question, question.getCorrectOption());
        String originalCorrectText = correctKey != null
                ? getOptionText(question, correctKey)
                : question.getCorrectOption();

        if (originalCorrectText == null) {
            throw new RuntimeException("Question " + question.getQuestionId() +
                    " has a correct answer that does not match any available option.");
        }

        List<String> options = new ArrayList<>();
        if (question.getOptionA() != null && !question.getOptionA().isEmpty())
            options.add(question.getOptionA());
        if (question.getOptionB() != null && !question.getOptionB().isEmpty())
            options.add(question.getOptionB());
        if (question.getOptionC() != null && !question.getOptionC().isEmpty())
            options.add(question.getOptionC());
        if (question.getOptionD() != null && !question.getOptionD().isEmpty())
            options.add(question.getOptionD());

        if (options.size() < 2)
            return;

        Collections.shuffle(options, random);

        String[] keys = { "A", "B", "C", "D" };
        String newCorrectOption = null;

        for (int i = 0; i < options.size(); i++) {
            String optionText = options.get(i);

            switch (keys[i]) {
                case "A" -> question.setOptionA(optionText);
                case "B" -> question.setOptionB(optionText);
                case "C" -> question.setOptionC(optionText);
                case "D" -> question.setOptionD(optionText);
                default -> {
                }
            }

            if (areEquivalentAnswerTexts(originalCorrectText, optionText)) {
                newCorrectOption = keys[i];
            }
        }

        if (newCorrectOption != null) {
            question.setCorrectOption(newCorrectOption);
        }
    }

    public QuizResultResponse evaluateQuiz(Integer moduleId, Long quizId, QuizSubmissionRequest submission) {
        if (quizId != null) {
            Quiz quiz = quizRepository.findById(quizId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Quiz not found with id: " + quizId));
            if (quiz.getModule() == null || !moduleId.equals(quiz.getModule().getModuleId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Quiz " + quizId + " does not belong to module " + moduleId);
            }
        }
        // Build a complete question pool from ALL quizzes in this module
        // so we can find any question regardless of which quiz entity it belongs to
        Map<Long, Question> questionPool = new HashMap<>();
        List<Quiz> allQuizzes = quizRepository.findByModule_ModuleId(moduleId);
        for (Quiz q : allQuizzes) {
            if (q.getQuestions() != null) {
                for (Question question : q.getQuestions()) {
                    questionPool.put(question.getQuestionId(), question);
                }
            }
        }

        Map<Long, String> answers = submission.getAnswers() == null
                ? Collections.emptyMap()
                : submission.getAnswers();

        int correctCount = 0;
        int attemptedCount = 0;
        int totalQuestions = answers.size();
        List<QuizResultResponse.QuestionResult> questionResults = new ArrayList<>();

        for (Map.Entry<Long, String> entry : answers.entrySet()) {
            Long questionId = entry.getKey();
            String submittedAnswerText = entry.getValue();

            Question question = questionPool.get(questionId);
            if (question == null) {
                // Question not found – skip (should not happen in normal flow)
                continue;
            }

            // Resolve the correct answer text from the DB-stored option key
            String correctOptionKey = resolveAnswerToOptionKey(question, question.getCorrectOption());
            String correctText = correctOptionKey != null
                    ? getOptionText(question, correctOptionKey)
                    : question.getCorrectOption();

            // Determine if this question was attempted (non-null, non-empty answer)
            boolean attempted = submittedAnswerText != null && !submittedAnswerText.isBlank();

            // Find which option key the submitted text corresponds to (for review display)
            String selectedOptionKey = null;
            String selectedText = null;
            boolean isCorrect = false;

            if (attempted) {
                attemptedCount++;
                selectedOptionKey = resolveAnswerToOptionKey(question, submittedAnswerText);
                selectedText = submittedAnswerText;

                // Pure text-based comparison: compare submitted text against correct text
                isCorrect = areEquivalentAnswerTexts(selectedText, correctText);
                if (isCorrect)
                    correctCount++;
            }

            questionResults.add(new QuizResultResponse.QuestionResult(
                    question.getQuestionId(),
                    question.getQuestionText(),
                    selectedOptionKey,
                    correctOptionKey,
                    selectedText,
                    correctText,
                    isCorrect,
                    attempted));
        }

        // Percentage is based on ALL questions served to the student, not just the
        // attempted ones — otherwise answering a single question correctly would
        // score 100% and bypass the module pass gate.
        double percentage = totalQuestions > 0
                ? Math.round((double) correctCount / totalQuestions * 100.0)
                : 0;
        boolean passed = percentage >= 50;

        return new QuizResultResponse(correctCount, totalQuestions, attemptedCount, percentage, passed,
                Collections.emptyList());
    }

    private String getOptionText(Question question, String optionKey) {
        if (optionKey == null)
            return null;
        return switch (optionKey) {
            case "A" -> question.getOptionA();
            case "B" -> question.getOptionB();
            case "C" -> question.getOptionC();
            case "D" -> question.getOptionD();
            default -> null;
        };
    }

    private String resolveAnswerToOptionKey(Question question, String answer) {
        if (answer == null || answer.isBlank())
            return null;

        // The stored correct_option is a KEY (A/B/C/D) and students may submit a
        // key or full option text. A single label/letter/digit must be interpreted
        // as a KEY first — otherwise a question whose option TEXT happens to be a
        // bare letter/digit (e.g. an option literally "B" or "1") would be
        // mis-resolved to the option whose text matches, producing false
        // correct/incorrect results.
        String label = normalizeLabel(answer);
        if (label != null && getOptionMap(question).containsKey(label)) {
            return label;
        }

        Map<String, String> optionMap = getOptionMap(question);
        for (Map.Entry<String, String> entry : optionMap.entrySet()) {
            if (areEquivalentAnswerTexts(entry.getValue(), answer)) {
                return entry.getKey();
            }
        }

        return null;
    }

    private Map<String, String> getOptionMap(Question question) {
        Map<String, String> map = new LinkedHashMap<>();
        if (question.getOptionA() != null && !question.getOptionA().isBlank())
            map.put("A", question.getOptionA());
        if (question.getOptionB() != null && !question.getOptionB().isBlank())
            map.put("B", question.getOptionB());
        if (question.getOptionC() != null && !question.getOptionC().isBlank())
            map.put("C", question.getOptionC());
        if (question.getOptionD() != null && !question.getOptionD().isBlank())
            map.put("D", question.getOptionD());
        return map;
    }

    private String normalizeForComparison(String value) {
        if (value == null)
            return "";

        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase()
                .trim();

        normalized = normalized.replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit}<>+=*/%.-]+", " ");

        return normalized.replaceAll("\\s+", " ").trim();
    }

    private boolean areEquivalentAnswerTexts(String left, String right) {
        if (left == null || right == null)
            return false;
        return normalizeForComparison(left).equals(normalizeForComparison(right));
    }

    private String normalizeLabel(String value) {
        if (value == null)
            return null;
        String normalized = value.trim().toUpperCase();
        return switch (normalized) {
            case "A", "OPTION A", "1" -> "A";
            case "B", "OPTION B", "2" -> "B";
            case "C", "OPTION C", "3" -> "C";
            case "D", "OPTION D", "4" -> "D";
            default -> null;
        };
    }

    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public void deleteQuiz(Integer moduleId, Long quizId, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        Quiz quiz = quizRepository.findById(quizId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Quiz not found with id: " + quizId));

        if (quiz.getModule() == null || !moduleId.equals(quiz.getModule().getModuleId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Quiz " + quizId + " does not belong to module " + moduleId);
        }

        // Frozen per-attempt question rows reference quiz_attempts and must be
        // removed before the attempts (and finally the quiz) can be deleted.
        quizAttemptQuestionRepository.deleteByAttempt_Quiz_QuizId(quizId);
        quizAttemptRepository.deleteByQuiz_QuizId(quizId);
        quizRepository.delete(quiz);
    }

    // ─── Level Quiz (Overall Quiz per course level) ────────────────────────

    /**
     * Saves an OVERALL QUIZ owned by a course level. The quiz carries NO module
     * (module = null); only the level association drives the student flow. When a
     * level quiz is saved with questions, each question's quiz back-reference is
     * linked here so the directional relationship stays consistent.
     */
    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Quiz saveLevelQuiz(Long levelId, Quiz quiz, String instructorEmail) {
        authorizationPolicyService.assertLevelOwner(levelId, instructorEmail);
        // Create is create: a client-supplied quizId would be merged into an existing
        // quiz row, re-parenting another level's quiz (and locking its real owner out).
        // Existing quizzes are only mutated through updateLevelQuizSettings.
        if (quiz != null && quiz.getQuizId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "quizId must not be supplied when creating a level quiz");
        }
        CourseLevel level = courseLevelRepository.findById(levelId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Level not found with id: " + levelId));

        quiz.setLevel(level);
        quiz.setModule(null);

        if (quiz.getQuestions() != null) {
            for (Question q : quiz.getQuestions()) {
                q.setQuiz(quiz);
            }
        }

        // Normalize every instructor save path, including the JSON create path.
        quiz.setQuestionsPerAttempt(normalizeQuestionsPerAttempt(
                quiz.getQuestionsPerAttempt(), quiz.getQuestions()));

        if (quiz.getPassingPercentage() != null && quiz.getPassingPercentage() >= 0 && quiz.getPassingPercentage() <= 100) {
            level.setQuizPassPercent(quiz.getPassingPercentage());
            courseLevelRepository.save(level);
        }

        return quizRepository.save(quiz);
    }

    /** Lists the level's quizzes (with their question pool for instructor/admin). */
    public List<Quiz> getQuizzesByLevel(Long levelId, String instructorEmail) {
        authorizationPolicyService.assertLevelOwner(levelId, instructorEmail);
        return quizRepository.findByLevel_LevelId(levelId);
    }

    /**
     * Updates an existing level quiz's title / description / QPA / Duration /
     * Published / Marks / Passing %. Mirrors updateQuizSettings but validates the
     * quiz belongs to the given LEVEL (measured by level_id).
     */
    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Quiz updateLevelQuizSettings(Long levelId, Long quizId, String title, String description,
                                        Integer questionsPerAttempt, Integer durationMinutes,
                                        Boolean published, Integer marksPerQuestion, Double passingPercentage,
                                        String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        Quiz quiz = findQuiz(quizId);

        if (quiz.getLevel() == null || !levelId.equals(quiz.getLevel().getLevelId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Quiz " + quizId + " does not belong to level " + levelId);
        }

        // A settings update that carries no setting at all is a client bug, not a
        // successful save. Answering 200 made an empty (or wrongly-shaped) body look
        // like it had been applied; reject it explicitly instead of silently no-oping.
        if (title == null && description == null && questionsPerAttempt == null
                && durationMinutes == null && published == null
                && marksPerQuestion == null && passingPercentage == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "No quiz settings were supplied");
        }

        if (title != null && !title.isBlank()) {
            quiz.setTitle(title.trim());
        }
        if (description != null) {
            quiz.setDescription(description.trim());
        }
        if (questionsPerAttempt != null) {
            quiz.setQuestionsPerAttempt(normalizeQuestionsPerAttempt(
                    questionsPerAttempt, quiz.getQuestions()));
        }
        if (durationMinutes != null) {
            if (durationMinutes <= 0) {
                quiz.setDurationMinutes(null);
            } else {
                quiz.setDurationMinutes(durationMinutes);
            }
        }
        if (published != null) {
            quiz.setPublished(published);
        }
        if (marksPerQuestion != null && marksPerQuestion > 0) {
            quiz.setMarksPerQuestion(marksPerQuestion);
        }
        if (passingPercentage != null && passingPercentage >= 0 && passingPercentage <= 100) {
            quiz.setPassingPercentage(passingPercentage);

            // The level's quizPassPercent is the authoritative pass threshold
            // for progression (evaluateLevelQuiz, submitLevelQuizAttempt, and the
            // student dashboards all read level.quizPassPercent). Write the quiz
            // setting through to the level so an instructor's pass-% edit for the
            // overall quiz actually takes effect.
            CourseLevel level = quiz.getLevel();
            if (level != null) {
                level.setQuizPassPercent(passingPercentage);
                courseLevelRepository.save(level);
            }
        }

        return quizRepository.save(quiz);
    }

    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Quiz toggleLevelQuizPublish(Long levelId, Long quizId, boolean published, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        Quiz quiz = findQuiz(quizId);

        if (quiz.getLevel() == null || !levelId.equals(quiz.getLevel().getLevelId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Quiz " + quizId + " does not belong to level " + levelId);
        }

        quiz.setPublished(published);
        return quizRepository.save(quiz);
    }

    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public void deleteLevelQuiz(Long levelId, Long quizId, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        Quiz quiz = quizRepository.findById(quizId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Quiz not found with id: " + quizId));

        if (quiz.getLevel() == null || !levelId.equals(quiz.getLevel().getLevelId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Quiz " + quizId + " does not belong to level " + levelId);
        }

        // Frozen per-attempt question rows reference quiz_attempts and must be
        // removed before the attempts (and finally the quiz) can be deleted.
        quizAttemptQuestionRepository.deleteByAttempt_Quiz_QuizId(quizId);
        quizAttemptRepository.deleteByQuiz_QuizId(quizId);
        quizRepository.delete(quiz);
    }

    // ─── Level Quiz Question CRUD ────────────────────────────────────────
    // Individual question management (add / edit / delete one question at a
    // time) for the level's OVERALL QUIZ. Mirrors the CSV upload's validation
    // and answers the missing "Management UI" half of the quiz flow.

    /**
     * Adds a single question to a level quiz. Question flags mirror the CSV
     * upload contract: non-empty stem, 4 non-empty options, and a normalized
     * correct option (A-D, 1-4, "Option N", or exact option text allowed).
     */
    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Question addLevelQuizQuestion(Long levelId, Long quizId, Question request, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        Quiz quiz = requireLevelQuiz(levelId, quizId);

        Question question = new Question();
        question.setQuiz(quiz);
        applyQuestionPayload(question, request);

        return questionRepository.save(question);
    }

    /**
     * Updates a single question of a level quiz. Non-null fields are applied
     * selectively so a partial payload can never blank a required field.
     */
    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public Question updateLevelQuizQuestion(Long levelId, Long quizId, Long questionId,
                                            Question request, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        requireLevelQuiz(levelId, quizId);

        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Question not found with id: " + questionId));

        if (question.getQuiz() == null || !quizId.equals(question.getQuiz().getQuizId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Question " + questionId + " does not belong to quiz " + quizId);
        }

        applyQuestionPayload(question, request);
        return questionRepository.save(question);
    }

    /** Deletes a single question from a level quiz (frozen attempt rows are unrelated). */
    @Transactional
    @PreAuthorize("hasAuthority('MODULE_EDIT')")
    public void deleteLevelQuizQuestion(Long levelId, Long quizId, Long questionId,
                                        String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        requireLevelQuiz(levelId, quizId);

        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Question not found with id: " + questionId));

        if (question.getQuiz() == null || !quizId.equals(question.getQuiz().getQuizId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Question " + questionId + " does not belong to quiz " + quizId);
        }

        questionRepository.delete(question);
    }

    /** Loads the quiz and verifies it belongs to the given level. */
    private Quiz requireLevelQuiz(Long levelId, Long quizId) {
        Quiz quiz = findQuiz(quizId);
        if (quiz.getLevel() == null || !levelId.equals(quiz.getLevel().getLevelId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Quiz " + quizId + " does not belong to level " + levelId);
        }
        return quiz;
    }

    /**
     * Copies validated question fields from a request onto a managed question.
     * Validation mirrors QuizUploadService.parseCSV: stem required, all four
     * options required, correct answer required and normalized to a letter.
     */
    private void applyQuestionPayload(Question target, Question request) {
        String text = request.getQuestionText();
        if (text == null || text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Question text is required.");
        }
        target.setQuestionText(text.trim());

        String code = request.getCode();
        target.setCode(code == null || code.isBlank() ? null : code.trim());

        String optionA = request.getOptionA();
        String optionB = request.getOptionB();
        String optionC = request.getOptionC();
        String optionD = request.getOptionD();
        if (isBlank(optionA) || isBlank(optionB) || isBlank(optionC) || isBlank(optionD)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "All four options are required.");
        }
        target.setOptionA(optionA.trim());
        target.setOptionB(optionB.trim());
        target.setOptionC(optionC.trim());
        target.setOptionD(optionD.trim());

        String correct = normalizeCorrectOption(request.getCorrectOption(), target);
        if (correct == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Correct answer is required. Use option letter A-D (or the option text).");
        }
        target.setCorrectOption(correct);

        Integer marks = request.getMarks();
        target.setMarks(marks != null && marks > 0 ? marks : 1);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * Normalizes the correct-answer field to a single option letter (A-D), the
     * format QuestionService stores and the exam resolves. Accepts the same
     * forms the upload parser does: "A"-"D", "1"-"4", "Option N", or the exact
     * option text from the (already normalized) target options.
     */
    private String normalizeCorrectOption(String answer, Question target) {
        if (answer == null || answer.isBlank()) {
            return null;
        }
        String compact = answer.trim().toUpperCase().replaceAll("\\s+", " ");
        if (compact.matches("^[A-D]$")) {
            return compact;
        }
        if (compact.matches("^(?:OPTION\\s+)?[A-D]$")) {
            return String.valueOf(compact.charAt(compact.length() - 1));
        }
        if (compact.matches("^[1-4]$")) {
            return String.valueOf((char) ('A' + Integer.parseInt(compact) - 1));
        }
        if (answer.trim().equalsIgnoreCase(target.getOptionA())) return "A";
        if (answer.trim().equalsIgnoreCase(target.getOptionB())) return "B";
        if (answer.trim().equalsIgnoreCase(target.getOptionC())) return "C";
        if (answer.trim().equalsIgnoreCase(target.getOptionD())) return "D";
        return null;
    }

    private int resolveDrawCount(Quiz quiz, int poolSize) {
        Integer qpa = quiz.getQuestionsPerAttempt();
        if (qpa != null && qpa > 0) {
            return Math.min(qpa, poolSize);
        }
        return poolSize;
    }

    /**
     * Begins (or resumes) a level-quiz attempt for a student.
     *
     * <p>On first open this draws a RANDOM subset of the quiz's question pool
     * (Questions-Per-Attempt when configured, otherwise the whole pool), persists
     * it to {@code quiz_attempt_questions} and returns an IN-PROGRESS attempt
     * (submittedAt == null). On re-entry (refresh / navigation) the same
     * in-progress attempt and its frozen question set are returned unchanged, so
     * the student is always served exactly the questions they started with.</p>
     *
     * @return the in-progress (or newly created) attempt with its persisted subset
     */
    /**
     * Serialises quiz-attempt creation per (student, quiz).
     *
     * <p>Opening a quiz is a GET, so it is trivially triggered twice — a double
     * click, two browser tabs, or a client retry. Two concurrent starts each
     * find "no live attempt", each create one, and the student ends up with two
     * live attempts carrying DIFFERENT frozen question sets. The student then
     * answers one of them while the other is orphaned forever.
     *
     * <p>The lock is released in {@code afterCompletion}, i.e. after the
     * transaction has committed, so the next waiter observes the committed
     * attempt instead of racing it. When no transaction is active (unit tests)
     * it is released inline.
     */
    private final ConcurrentMap<String, ReentrantLock> attemptStartLocks = new ConcurrentHashMap<>();

    private ReentrantLock attemptStartLock(Integer studentId, Long quizId) {
        return attemptStartLocks.computeIfAbsent(studentId + ":" + quizId, k -> new ReentrantLock());
    }

    private void releaseAttemptStartLock(String key, ReentrantLock lock) {
        lock.unlock();
        // Drop the map entry once the lock is free again so the map does not
        // grow with every student/quiz pair ever seen.
        if (!lock.isLocked() && !lock.hasQueuedThreads()) {
            attemptStartLocks.remove(key, lock);
        }
    }

    @Transactional
    public QuizAttempt beginLevelQuizAttempt(Long quizId, Integer studentId, boolean forceNewAttempt) {
        String lockKey = studentId + ":" + quizId;
        ReentrantLock lock = attemptStartLock(studentId, quizId);
        lock.lock();
        boolean releaseInline = true;
        try {
            final String key = lockKey;
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        releaseAttemptStartLock(key, lock);
                    }
                });
                releaseInline = false;
            }
            return beginLevelQuizAttemptLocked(quizId, studentId, forceNewAttempt);
        } finally {
            if (releaseInline) {
                releaseAttemptStartLock(lockKey, lock);
            }
        }
    }

    /**
     * The actual attempt creation, run while the per-(student, quiz) lock is
     * held. Split out so the lock wrapper above can own the lock lifecycle.
     */
    private QuizAttempt beginLevelQuizAttemptLocked(Long quizId, Integer studentId, boolean forceNewAttempt) {
        Quiz quiz = findQuiz(quizId);
        if (!Boolean.TRUE.equals(quiz.getPublished())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This quiz is not currently published.");
        }
        User student = userRepository.findById(studentId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "User not found with id: " + studentId));

        List<Question> pool = quiz.getQuestions() == null ? List.of() : quiz.getQuestions();
        int drawCount = resolveDrawCount(quiz, pool.size());

        // Re-entry: reuse an existing in-progress attempt ONLY IF:
        // 1. Not an explicit reattempt (forceNewAttempt == false)
        // 2. The deadline has not passed (not expired)
        // 3. The question count in the attempt matches current drawCount
        if (!forceNewAttempt) {
            List<QuizAttempt> inProgress = quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(studentId, quizId);
            for (QuizAttempt a : inProgress) {
                // If deadline has passed, finalize/close the attempt so it does not linger as active
                if (a.getDeadlineAt() != null && LocalDateTime.now().isAfter(a.getDeadlineAt())) {
                    a.setSubmittedAt(a.getDeadlineAt());
                    quizAttemptRepository.saveAndFlush(a);
                    continue;
                }
                List<QuizAttemptQuestion> existingQuestions = quizAttemptQuestionRepository
                    .findByAttempt_AttemptIdOrderByPositionAsc(a.getAttemptId());
                if (!existingQuestions.isEmpty() && existingQuestions.size() == drawCount) {
                    return a;
                } else {
                    // Stale question count (e.g. QPA changed) or empty questions; close previous attempt
                    LocalDateTime closedAt = a.getDeadlineAt() != null && LocalDateTime.now().isAfter(a.getDeadlineAt())
                            ? a.getDeadlineAt()
                            : LocalDateTime.now();
                    a.setSubmittedAt(closedAt);
                    quizAttemptRepository.saveAndFlush(a);
                }
            }
        } else {
            // Reattempt requested. Only attempts that are NOT actually running may be
            // closed here: an attempt that was never started (no timer yet) or one whose
            // deadline has already passed is stale bookkeeping and is discarded exactly as
            // before. A LIVE attempt (started, still inside its own deadline, not
            // submitted) must never be closed by this call.
            List<QuizAttempt> inProgress = quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(studentId, quizId);
            for (QuizAttempt a : inProgress) {
                if (isLiveQuizAttempt(a)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "You already have a quiz attempt in progress. Submit it before starting a new attempt.");
                }
                LocalDateTime closedAt = a.getDeadlineAt() != null && LocalDateTime.now().isAfter(a.getDeadlineAt())
                        ? a.getDeadlineAt()
                        : LocalDateTime.now();
                a.setSubmittedAt(closedAt);
                quizAttemptRepository.saveAndFlush(a);
            }
        }

        // Before creating a new unsubmitted attempt, ensure that all unsubmitted non-live attempts
        // for this (student, quiz) are flushed as submitted so MySQL's live_marker becomes NULL.
        List<QuizAttempt> remaining = quizAttemptRepository
            .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(studentId, quizId);
        for (QuizAttempt r : remaining) {
            if (isLiveQuizAttempt(r)) {
                if (!forceNewAttempt) {
                    return r;
                }
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have a quiz attempt in progress. Submit it before starting a new attempt.");
            }
            r.setSubmittedAt(r.getDeadlineAt() != null && LocalDateTime.now().isAfter(r.getDeadlineAt())
                    ? r.getDeadlineAt()
                    : LocalDateTime.now());
            quizAttemptRepository.saveAndFlush(r);
        }
        quizAttemptRepository.flush();

        int marksPerQ = quiz.getMarksPerQuestion() != null ? quiz.getMarksPerQuestion() : 1;
        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(quiz);
        attempt.setStudent(student);
        attempt.setLevel(quiz.getLevel());
        attempt.setCourse(quiz.getLevel() != null ? quiz.getLevel().getCourse() : null);
        attempt.setScore(0);
        attempt.setTotalMarks(drawCount * marksPerQ);
        attempt.setPercentage(0.0);
        attempt.setSubmittedAt(null);
        attempt.setAttemptDate(LocalDateTime.now());
        // STU-017: the countdown is NOT minted here. The timer starts at the explicit
        // Start click (POST /student/levels/{levelId}/quiz/start), so time spent reading
        // instructions never consumes exam time. An unstarted attempt (startedAt == null)
        // carries no deadline, is never expired/closed by re-entry, and cannot be
        // submitted (submitLevelQuizAttempt rejects it) — server-authoritative either way.
        // The module path (beginModuleQuizAttempt) starts its timer immediately after
        // creation, since its route IS the start action.
        attempt.setStartedAt(null);
        attempt.setDeadlineAt(null);
        QuizAttempt saved;
        try {
            saved = quizAttemptRepository.save(attempt);
            quizAttemptRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            List<QuizAttempt> existing = quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(studentId, quizId);
            if (!existing.isEmpty()) {
                if (!forceNewAttempt) {
                    return existing.get(0);
                }
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have a quiz attempt in progress. Submit it before starting a new attempt.");
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "You already have a quiz attempt in progress. Submit it before starting a new attempt.");
        }

        // Random subset, freshly shuffled order on every attempt / reattempt
        List<Question> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled, RANDOM);
        int count = Math.min(drawCount, shuffled.size());
        for (int i = 0; i < count; i++) {
            QuizAttemptQuestion qaq = new QuizAttemptQuestion();
            qaq.setAttempt(saved);
            qaq.setQuestion(shuffled.get(i));
            qaq.setPosition(i);
            qaq.setStudentAnswer(null);
            quizAttemptQuestionRepository.save(qaq);
        }
        return saved;
    }

    /**
     * True while an attempt is genuinely in flight: it has been started (so its server
     * countdown exists), has not been submitted, and its deadline has not passed. Such an
     * attempt owns the quiz until it ends; a reattempt request may not discard it.
     */
    private boolean isLiveQuizAttempt(QuizAttempt attempt) {
        if (attempt == null || attempt.getSubmittedAt() != null || attempt.getStartedAt() == null) {
            return false;
        }
        return attempt.getDeadlineAt() == null || !LocalDateTime.now().isAfter(attempt.getDeadlineAt());
    }

    @Transactional
    public QuizAttempt beginLevelQuizAttempt(Long quizId, Integer studentId) {
        return beginLevelQuizAttempt(quizId, studentId, false);
    }

    /**
     * Starts (or resumes) a level-quiz attempt and mints its server-authoritative
     * countdown if it has not started yet.
     *
     * <p>Set-once: an already-started attempt keeps its original deadline, so a
     * refresh can never extend the timer. Called by the level-quiz Start button
     * (STU-017 — timer origin is the Start click, not the page GET).</p>
     */
    @Transactional
    public QuizAttempt startLevelQuizAttempt(Long quizId, Integer studentId) {
        return startAttemptTimer(beginLevelQuizAttempt(quizId, studentId, false));
    }

    /** Mints startedAt + deadlineAt on an unstarted attempt; no-op once started. */
    private QuizAttempt startAttemptTimer(QuizAttempt attempt) {
        if (attempt == null || attempt.getStartedAt() != null) {
            return attempt;
        }
        LocalDateTime startedAt = LocalDateTime.now();
        attempt.setStartedAt(startedAt);
        Integer duration = attempt.getQuiz() != null ? attempt.getQuiz().getDurationMinutes() : null;
        attempt.setDeadlineAt(duration != null && duration > 0 ? startedAt.plusMinutes(duration) : null);
        return quizAttemptRepository.save(attempt);
    }

    /**
     * Read-only view of the attempt a student should resume on this quiz, if any
     * (STU-A08).
     *
     * <p>Opening the quiz page used to run {@code beginLevelQuizAttempt}, which is a
     * WRITE: it created an attempt on first view, stamped expired attempts as submitted,
     * and closed attempts whose question count no longer matched the current QPA. A page
     * read must not mutate exam state — and it must not be able to destroy an attempt just
     * by being fetched (a background tab reload, a link prefetch, or a stale browser
     * session replay would all do it).</p>
     *
     * <p>This method answers the same question without writing: the newest unsubmitted
     * attempt whose frozen draw still matches the quiz's planned draw and whose deadline
     * has not passed, or {@code null} when there is nothing to resume. Expired and
     * stale-count attempts are simply not returned; they are still closed by the
     * legitimate write paths (Start / Retake), so behaviour on those paths is unchanged.</p>
     */
    @Transactional(readOnly = true)
    public QuizAttempt findLevelQuizAttempt(Long quizId, Integer studentId) {
        Quiz quiz = findQuiz(quizId);
        List<Question> pool = quiz.getQuestions() == null ? List.of() : quiz.getQuestions();
        int drawCount = resolveDrawCount(quiz, pool.size());
        List<QuizAttempt> inProgress = quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(studentId, quizId);
        for (QuizAttempt attempt : inProgress) {
            if (attempt.getDeadlineAt() != null && LocalDateTime.now().isAfter(attempt.getDeadlineAt())) {
                // Expired: not resumable. Closed by the next Start/Retake, not by a read.
                continue;
            }
            List<QuizAttemptQuestion> existingQuestions = quizAttemptQuestionRepository
                    .findByAttempt_AttemptIdOrderByPositionAsc(attempt.getAttemptId());
            if (!existingQuestions.isEmpty() && existingQuestions.size() == drawCount) {
                return attempt;
            }
        }
        return null;
    }

    /**
     * How many questions an attempt on this quiz would draw — the configured
     * questions-per-attempt capped by the live pool (same rule as
     * {@link #beginLevelQuizAttempt}). Exposed so the start screen can honestly
     * advertise the draw before any attempt exists, without creating one.
     */
    @Transactional(readOnly = true)
    public int resolvePlannedDrawCount(Quiz quiz) {
        if (quiz == null) {
            return 0;
        }
        List<Question> pool = quiz.getQuestions() == null ? List.of() : quiz.getQuestions();
        return resolveDrawCount(quiz, pool.size());
    }

    /**
     * Begins (or resumes) a module-quiz attempt for a student. Mirrors the
     * level-quiz flow so the legacy module path is equally QPA-aware,
     * refresh-stable, and timer-enforced.
     *
     * @return the in-progress (or newly created) attempt with its frozen subset,
     *         or null when the module has no published quiz
     */
    @Transactional
    public QuizAttempt beginModuleQuizAttempt(Integer moduleId, Integer studentId, Long quizId, boolean reattempt) {
        Quiz quiz = null;
        if (quizId != null) {
            quiz = quizRepository.findById(quizId).orElse(null);
            if (quiz != null && (quiz.getModule() == null || !moduleId.equals(quiz.getModule().getModuleId()))) {
                quiz = null;
            }
        }
        if (quiz == null) {
            List<Quiz> quizzes = quizRepository.findByModule_ModuleId(moduleId);
            quiz = quizzes.stream()
                    .filter(q -> Boolean.TRUE.equals(q.getPublished()))
                    .findFirst()
                    .orElse(null);
        }
        if (quiz == null || !Boolean.TRUE.equals(quiz.getPublished())) {
            return null;
        }
        // The module route is literally GET /quizzes/start — its timer begins here
        // (legacy contract preserved); the level path defers to an explicit Start click.
        return startAttemptTimer(beginLevelQuizAttempt(quiz.getQuizId(), studentId, reattempt));
    }

    @Transactional
    public QuizAttempt beginModuleQuizAttempt(Integer moduleId, Integer studentId, Long quizId) {
        return beginModuleQuizAttempt(moduleId, studentId, quizId, false);
    }

    @Transactional
    public QuizAttempt beginModuleQuizAttempt(Integer moduleId, Integer studentId) {
        return beginModuleQuizAttempt(moduleId, studentId, null, false);
    }

    /** The frozen question set (in drawn order) for an attempt. */
    public List<QuizAttemptQuestion> getAttemptQuestions(Long attemptId) {
        return quizAttemptQuestionRepository.findByAttempt_AttemptIdOrderByPositionAsc(attemptId);
    }

    /**
     * Grace allowed after the server deadline before a submission is treated as LATE.
     *
     * <p>Within the grace the client payload is still authoritative (a slow network or a
     * browser freeze at the buzzer must not lose the last answer). Past it, the payload is
     * ignored and the attempt is graded from the answers the server already holds — see
     * {@link #saveAttemptAnswer}.</p>
     */
    static final long QUIZ_SUBMIT_GRACE_SECONDS = 120L;

    /**
     * Persists ONE answer while the attempt is running — the server-side copy that makes a
     * hard deadline fair instead of punitive.
     *
     * <p>Everything is re-checked against the server: the attempt must exist, belong to the
     * caller, belong to this quiz, have been started, not already be submitted, and still be
     * inside its deadline (+ grace). The question must be part of this attempt's frozen
     * draw, and the value must resolve to one of its options. A blank value clears the
     * answer, which is how the client un-selects.</p>
     *
     * <p>The raw answer text the client sent is stored (not a re-mapped key), matching what
     * {@link #submitLevelQuizAttempt} persists, so the exam UI can restore the exact
     * selection it rendered.</p>
     */
    @Transactional
    public QuizAttempt saveAttemptAnswer(Long attemptId, Long quizId, Integer studentId,
                                         Long questionId, String answer) {
        QuizAttempt attempt = quizAttemptRepository.findById(attemptId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Attempt not found with id: " + attemptId));
        if (!attempt.getQuiz().getQuizId().equals(quizId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Attempt " + attemptId + " does not belong to quiz " + quizId);
        }
        if (attempt.getStudent() == null || !attempt.getStudent().getUserId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "You can only answer your own quiz attempt");
        }
        if (attempt.getSubmittedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "This attempt has already been submitted");
        }
        if (attempt.getStartedAt() == null) {
            // An unstarted attempt has no deadline, so accepting answers would let a client
            // answer the whole paper before ever pressing Start.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "This quiz attempt has not been started yet. Open the quiz and click Start Quiz.");
        }
        if (attempt.getDeadlineAt() != null && LocalDateTime.now()
                .isAfter(attempt.getDeadlineAt().plusSeconds(QUIZ_SUBMIT_GRACE_SECONDS))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "The quiz time limit has expired. Answers can no longer be saved for this attempt.");
        }

        List<QuizAttemptQuestion> subset = quizAttemptQuestionRepository
            .findByAttempt_AttemptIdOrderByPositionAsc(attemptId);
        QuizAttemptQuestion target = subset.stream()
            .filter(q -> q.getQuestion() != null && questionId != null
                && questionId.equals(q.getQuestion().getQuestionId()))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Question " + questionId + " is not part of this attempt"));

        String text = answer == null || answer.isBlank() ? null : answer.trim();
        if (text != null && resolveAnswerToOptionKey(target.getQuestion(), text) == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "The selected option is not one of this question's options");
        }
        target.setStudentAnswer(text);
        quizAttemptQuestionRepository.save(target);
        return attempt;
    }

    /**
     * Submits and scores an in-progress level-quiz attempt.
     *
     * <p>Scoring is scoped strictly to the attempt's persisted question subset
     * (never the whole module pool), each per-question answer is persisted back
     * to {@code quiz_attempt_questions}, and the attempt is marked submitted. The
     * returned percentage is relative to the drawn subset; the authoritative
     * pass/fail for level progression is applied later by
     * {@code LevelProgressionService.evaluateLevelQuiz} against the stored
     * percentage and the level's {@code quizPassPercent}.</p>
     */
    @Transactional
    public QuizResultResponse submitLevelQuizAttempt(Long attemptId, Long quizId, Integer studentId,
                                                     Map<Long, String> answers) {
        QuizAttempt attempt = quizAttemptRepository.findById(attemptId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Attempt not found with id: " + attemptId));

        if (!attempt.getQuiz().getQuizId().equals(quizId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Attempt " + attemptId + " does not belong to quiz " + quizId);
        }
        if (!attempt.getStudent().getUserId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Cannot submit another student's attempt");
        }
        if (attempt.getSubmittedAt() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "This attempt has already been submitted");
        }
        if (attempt.getStartedAt() == null) {
            // Unstarted (deferred) attempts cannot be submitted — otherwise a client
            // could skip the Start click and submit with no deadline at all.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "This quiz attempt has not been started yet. Open the quiz and click Start Quiz.");
        }

        // Server-authoritative timer end: once the deadline passes, the attempt is
        // closed and graded with whatever the student has answered — it cannot be
        // extended by refreshing or delaying submission.
        boolean timeExpired = attempt.getDeadlineAt() != null
                && LocalDateTime.now().isAfter(attempt.getDeadlineAt());

        List<QuizAttemptQuestion> subset = quizAttemptQuestionRepository
            .findByAttempt_AttemptIdOrderByPositionAsc(attemptId);
        if (subset.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "No questions assigned to this attempt");
        }

        Map<Long, String> submitted = answers == null ? Collections.emptyMap() : answers;

        // LATE SUBMISSION IS BOUNDED. Beyond deadline + grace the client payload is
        // ignored and the attempt is graded from the answers the server already holds
        // (persisted by saveAttemptAnswer while the attempt was live).
        //
        // Two failures this closes at once: grading the payload let a client that
        // suppressed its own countdown keep answering after time was up (the timer was
        // advisory at submit time); refusing the submission outright would zero a student
        // whose tab died at the buzzer, which is unfair precisely because the work existed.
        // Autosave is what makes the strict rule safe to apply.
        boolean lateBeyondGrace = attempt.getDeadlineAt() != null && LocalDateTime.now()
            .isAfter(attempt.getDeadlineAt().plusSeconds(QUIZ_SUBMIT_GRACE_SECONDS));
        if (lateBeyondGrace) {
            Map<Long, String> persisted = new java.util.HashMap<>();
            for (QuizAttemptQuestion qaq : subset) {
                if (qaq.getQuestion() == null || qaq.getQuestion().getQuestionId() == null) continue;
                if (qaq.getStudentAnswer() == null || qaq.getStudentAnswer().isBlank()) continue;
                persisted.put(qaq.getQuestion().getQuestionId(), qaq.getStudentAnswer());
            }
            submitted = persisted;
            timeExpired = true;
        }
        List<QuizResultResponse.QuestionResult> results = new ArrayList<>();
        int correctCount = 0;
        int attemptedCount = 0;

        for (QuizAttemptQuestion qaq : subset) {
            Question q = qaq.getQuestion();
            String submittedText = submitted.get(q.getQuestionId());
            boolean attempted = submittedText != null && !submittedText.isBlank();
            if (attempted) attemptedCount++;

            String correctOptionKey = resolveAnswerToOptionKey(q, q.getCorrectOption());
            String correctText = correctOptionKey != null
                    ? getOptionText(q, correctOptionKey)
                    : q.getCorrectOption();
            String selectedKey = attempted ? resolveAnswerToOptionKey(q, submittedText) : null;
            // Compare by resolved option KEY when both resolve (handles a client
            // submitting either a key or the full option text). Falls back to a
            // normalized text comparison when the correct option cannot be resolved.
            boolean isCorrect;
            if (attempted && correctOptionKey != null && selectedKey != null) {
                isCorrect = correctOptionKey.equals(selectedKey);
            } else {
                isCorrect = attempted && correctText != null
                        && areEquivalentAnswerTexts(submittedText, correctText);
            }
            if (isCorrect) correctCount++;

            qaq.setStudentAnswer(submittedText);
            quizAttemptQuestionRepository.save(qaq);

            results.add(new QuizResultResponse.QuestionResult(
                    q.getQuestionId(), q.getQuestionText(), selectedKey, correctOptionKey,
                    submittedText, correctText, isCorrect, attempted));
        }

        int totalQuestions = subset.size();
        double percentage = totalQuestions > 0
                ? Math.round((double) correctCount / totalQuestions * 100.0)
                : 0;
        double passPercent = (attempt.getLevel() != null && attempt.getLevel().getQuizPassPercent() != null)
                ? attempt.getLevel().getQuizPassPercent()
                : (attempt.getQuiz() != null && attempt.getQuiz().getPassingPercentage() != null
                    ? attempt.getQuiz().getPassingPercentage()
                    : 50.0);
        boolean passed = percentage >= passPercent;

        int marksPerQ = (attempt.getQuiz() != null && attempt.getQuiz().getMarksPerQuestion() != null)
                ? attempt.getQuiz().getMarksPerQuestion()
                : 1;
        int totalMarks = totalQuestions * marksPerQ;
        int earnedScore = correctCount * marksPerQ;

        attempt.setScore(earnedScore);
        attempt.setTotalMarks(totalMarks);
        attempt.setPercentage(percentage);

        // Atomic finalisation: the UPDATE only applies while the attempt is
        // still unsubmitted. A concurrent second submit therefore gets 0 rows
        // affected and is rejected with the same 409 the read-then-write check
        // above would have produced — without the TOCTOU window that let two
        // submits both score the attempt.
        int finalised = quizAttemptRepository.finaliseIfPending(
                attemptId, LocalDateTime.now(), earnedScore, totalMarks, percentage);
        if (finalised == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "This attempt has already been submitted");
        }
        attempt.setSubmittedAt(LocalDateTime.now());

        QuizResultResponse response =
                new QuizResultResponse(correctCount, totalQuestions, attemptedCount, percentage, passed, Collections.emptyList());
        response.setAttemptId(attempt.getAttemptId());
        response.setTimeExpired(timeExpired);
        return response;
    }

    public QuizAttempt saveQuizAttempt(Long quizId, Integer userId, int score, int totalMarks, double percentage) {
        Quiz quiz = findQuiz(quizId);
        User student = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "User not found with id: " + userId));

        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(quiz);
        attempt.setStudent(student);
        attempt.setScore(score);
        attempt.setTotalMarks(totalMarks);
        attempt.setPercentage(percentage);
        attempt.setAttemptDate(LocalDateTime.now());

        return quizAttemptRepository.save(attempt);
    }

    /**
     * Checks whether the student has already passed the quiz for a given module
     * (i.e. has at least one attempt with percentage >= 50).
     */
    public boolean hasStudentPassedModule(Integer userId, Integer moduleId) {
        if (userId == null || moduleId == null)
            return false;
        return quizAttemptRepository
                .existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(userId, moduleId, 50.0);
    }

    public QuizResultResponse evaluateAndSaveAttempt(Integer moduleId, Long quizId, QuizSubmissionRequest submission) {
        // Block reattempt if the student has already passed this module's quiz
        if (submission.getUserId() != null && hasStudentPassedModule(submission.getUserId(), moduleId)) {
            throw new IllegalStateException("You have already passed this quiz. Reattempt is not allowed.");
        }

        // Server-authoritative attempt path: when the client submits an attemptId
        // (from the /start endpoint / persisted frozen subset), score is scoped to
        // exactly the questions served to THAT attempt, with timer enforcement and
        // per-question answer persistence. This keeps the module-quiz path fully
        // consistent with the level-quiz path (QPA + refresh-stable + deadline).
        if (submission.getAttemptId() != null) {
            return submitLevelQuizAttempt(
                    submission.getAttemptId(), quizId, submission.getUserId(), submission.getAnswers());
        }

        // Legacy fallback: whole-pool scoring without a persisted subset.
        QuizResultResponse result = evaluateQuiz(moduleId, quizId, submission);

        if (submission.getUserId() != null) {
            QuizAttempt savedAttempt = saveQuizAttempt(
                    quizId,
                    submission.getUserId(),
                    result.getScore(),
                    result.getTotalAttempted(),
                    result.getPercentage());
            result.setAttemptId(savedAttempt.getAttemptId());
        }

        return result;
    }

    public List<QuizAttempt> getAttemptsByStudent(Integer userId) {
        return quizAttemptRepository.findByStudent_UserIdOrderByAttemptDateDesc(userId);
    }

    public List<QuizAttempt> getAttemptsByStudentAndModule(Integer userId, Integer moduleId) {
        return quizAttemptRepository
                .findByStudent_UserIdAndQuiz_Module_ModuleIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(userId, moduleId);
    }

    public List<QuizAttempt> getAttemptsByQuiz(Long quizId) {
        return quizAttemptRepository.findByQuiz_QuizIdOrderByAttemptDateDesc(quizId);
    }

    public List<QuizAttempt> getAttemptsByQuiz(Long quizId, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        return getAttemptsByQuiz(quizId);
    }
}