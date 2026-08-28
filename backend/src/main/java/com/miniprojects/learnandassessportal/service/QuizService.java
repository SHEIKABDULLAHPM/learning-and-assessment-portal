package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.QuizResultResponse;
import com.miniprojects.learnandassessportal.dto.QuizSubmissionRequest;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.Question;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class QuizService {
    private static final Random RANDOM = new Random();

    private final QuizRepository quizRepository;
    private final ModuleRepository moduleRepository;
    private final QuizAttemptRepository quizAttemptRepository;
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

        return quizRepository.save(quiz);
    }

    public List<Quiz> getQuizzesByModule(Integer moduleId, String instructorEmail) {
        authorizationPolicyService.assertModuleOwner(moduleId, instructorEmail);
        return quizRepository.findByModule_ModuleId(moduleId);
    }

    public Quiz getQuizById(Long quizId, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        return findQuiz(quizId);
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

        Collections.shuffle(allQuestions);
        int count = Math.min(numQuestions, allQuestions.size());
        List<Question> selectedQuestions = new ArrayList<>(allQuestions.subList(0, count));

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
                questionResults);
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

        Map<String, String> optionMap = getOptionMap(question);

        for (Map.Entry<String, String> entry : optionMap.entrySet()) {
            if (areEquivalentAnswerTexts(entry.getValue(), answer)) {
                return entry.getKey();
            }
        }

        String label = normalizeLabel(answer);
        if (label != null && optionMap.containsKey(label)) {
            return label;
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

        quizAttemptRepository.deleteByQuiz_QuizId(quizId);
        quizRepository.delete(quiz);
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
                .findByStudent_UserIdAndQuiz_Module_ModuleIdOrderByAttemptDateDesc(userId, moduleId);
    }

    public List<QuizAttempt> getAttemptsByQuiz(Long quizId) {
        return quizAttemptRepository.findByQuiz_QuizIdOrderByAttemptDateDesc(quizId);
    }

    public List<QuizAttempt> getAttemptsByQuiz(Long quizId, String instructorEmail) {
        authorizationPolicyService.assertQuizOwner(quizId, instructorEmail);
        return getAttemptsByQuiz(quizId);
    }
}