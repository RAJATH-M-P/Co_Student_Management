package com.example.demo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
class AdminQueryService {

    private static final int RESULT_LIMIT = 25;

    private final StudentRepository students;
    private final AttendanceRepository attendance;
    private final MarkRepository marks;
    private final FeeRepository fees;
    private final NoticeRepository notices;
    private final ObjectMapper objectMapper;

    AdminQueryService(
            StudentRepository students,
            AttendanceRepository attendance,
            MarkRepository marks,
            FeeRepository fees,
            NoticeRepository notices,
            ObjectMapper objectMapper) {
        this.students = students;
        this.attendance = attendance;
        this.marks = marks;
        this.fees = fees;
        this.notices = notices;
        this.objectMapper = objectMapper;
    }

    QueryResult answer(String message) {
        String query = message.toLowerCase(Locale.ROOT);

        if (containsAny(query, "overall college", "overall campus", "management report",
                "college summary", "campus summary", "dashboard summary")) {
            return overallSummary();
        }
        if (containsAny(query, "announcement", "notice")) {
            return announcementSummary();
        }
        if (query.contains("attendance")) {
            return attendanceAnswer(query);
        }
        if (containsAny(query, "mark", "score", "performance", "performing", "academic", "top")) {
            return academicAnswer(query);
        }
        if (containsAny(query, "fee", "fees", "payment", "collection", "due date")) {
            return feeAnswer(query);
        }
        if (containsAny(query, "student", "department", "college", "campus", "overall")) {
            return studentAnswer(query);
        }
        return new QueryResult(
                "GENERAL_ACADEMIC_ASSISTANCE",
                "No CampusSync database query was selected.",
                List.of()
        );
    }

    private QueryResult overallSummary() {
        List<Student> allStudents = students.findAll();
        List<Attendance> allAttendance = attendance.findAll();
        List<Mark> allMarks = marks.findAll();
        List<Fee> allFees = fees.findAll();
        long activeStudents = allStudents.stream()
                .filter(student -> "Active".equalsIgnoreCase(student.getStatus()))
                .count();
        long presentRecords = allAttendance.stream()
                .filter(record -> "Present".equalsIgnoreCase(record.getStatus()))
                .count();
        double marksObtained = allMarks.stream()
                .filter(mark -> mark.getMarksObtained() != null
                        && mark.getMaxMarks() != null && mark.getMaxMarks() > 0)
                .mapToDouble(Mark::getMarksObtained)
                .sum();
        double maximumMarks = allMarks.stream()
                .filter(mark -> mark.getMarksObtained() != null
                        && mark.getMaxMarks() != null && mark.getMaxMarks() > 0)
                .mapToDouble(Mark::getMaxMarks)
                .sum();
        double billed = allFees.stream().mapToDouble(fee -> amount(fee.getAmount())).sum();
        double collected = allFees.stream().mapToDouble(fee -> amount(fee.getPaidAmount())).sum();
        double pending = allFees.stream().mapToDouble(this::balance).sum();
        long noticeCount = notices.count();

        Map<String, Object> summary = row(
                "totalStudents", allStudents.size(),
                "activeStudents", activeStudents,
                "attendanceRecords", allAttendance.size(),
                "overallAttendancePercentage", percentage(presentRecords, allAttendance.size()),
                "validMarkRecords", allMarks.stream()
                        .filter(mark -> mark.getMarksObtained() != null
                                && mark.getMaxMarks() != null && mark.getMaxMarks() > 0)
                        .count(),
                "overallMarksPercentage", percentage(marksObtained, maximumMarks),
                "totalFeesBilled", billed,
                "totalFeesCollected", collected,
                "totalPendingFees", pending,
                "announcements", noticeCount
        );
        return result("OVERALL_COLLEGE_SUMMARY", summary, List.of(summary));
    }

    private QueryResult studentAnswer(String query) {
        List<Student> allStudents = students.findAll();
        Map<String, Long> departmentCounts = allStudents.stream()
                .collect(Collectors.groupingBy(
                        student -> department(student.getDepartment()),
                        TreeMap::new,
                        Collectors.counting()
                ));

        if (containsAny(query, "recent", "recently added", "newest")) {
            List<Map<String, Object>> rows = allStudents.stream()
                    .sorted(Comparator.comparing(
                            Student::getId,
                            Comparator.nullsLast(Comparator.reverseOrder())
                    ))
                    .limit(10)
                    .map(this::studentRow)
                    .toList();
            return result("RECENT_STUDENTS", Map.of(
                    "totalStudents", allStudents.size(),
                    "recentStudents", rows
            ), rows);
        }

        if (containsAny(query, "list of students", "list students", "student names",
                "names of students", "all students")) {
            List<Map<String, Object>> rows = studentsByDepartment(allStudents);
            return result("STUDENT_LIST", Map.of(
                    "totalStudents", allStudents.size(),
                    "displayedStudentCount", rows.size(),
                    "displayLimit", RESULT_LIMIT,
                    "departmentCounts", departmentCounts,
                    "students", rows
            ), rows);
        }

        if (containsAny(query, "search", "find")) {
            List<String> terms = searchTerms(query);
            if (!terms.isEmpty()) {
                List<Student> matches = allStudents.stream()
                        .filter(student -> matches(student, terms))
                        .sorted(Comparator.comparing(
                                Student::getName,
                                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
                        ))
                        .toList();
                boolean includeEmail = query.contains("email");
                List<Map<String, Object>> rows = matches.stream()
                        .limit(RESULT_LIMIT)
                        .map(student -> studentRow(student, includeEmail))
                        .toList();
                return result("STUDENT_SEARCH", Map.of(
                        "matchCount", matches.size(),
                        "displayLimit", RESULT_LIMIT,
                        "matches", rows.stream().map(this::withoutEmail).toList()
                ), rows);
            }
        }

        if (containsAny(query, "department", "highest")) {
            if (query.contains("all students") || query.contains("student list")
                    || query.contains("students by department")
                    || query.contains("students department-wise")
                    || query.contains("students department wise")) {
                List<Map<String, Object>> rows = studentsByDepartment(allStudents);
                return result("STUDENTS_BY_DEPARTMENT", Map.of(
                        "totalStudents", allStudents.size(),
                        "displayLimit", RESULT_LIMIT,
                        "departmentCounts", departmentCounts,
                        "displayedStudents", rows
                ), rows);
            }
            List<Map<String, Object>> rows = departmentCounts.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .map(entry -> row("department", entry.getKey(), "students", entry.getValue()))
                    .toList();
            return result("DEPARTMENT_SUMMARY", Map.of(
                    "totalStudents", allStudents.size(),
                    "departmentCounts", rows
            ), rows);
        }

        long active = allStudents.stream()
                .filter(student -> "Active".equalsIgnoreCase(student.getStatus()))
                .count();
        List<Map<String, Object>> departments = departmentCounts.entrySet().stream()
                .map(entry -> row("department", entry.getKey(), "students", entry.getValue()))
                .toList();
        Map<String, Object> facts = row(
                "totalStudents", allStudents.size(),
                "activeStudents", active,
                "inactiveOrOtherStudents", allStudents.size() - active,
                "departmentCounts", departments
        );
        if (containsAny(query, "overview", "student records")) {
            List<Map<String, Object>> studentRows = studentsByDepartment(allStudents);
            facts.put("displayedStudentCount", studentRows.size());
            facts.put("displayLimit", RESULT_LIMIT);
            facts.put("students", studentRows);
            return result("STUDENT_OVERVIEW", facts, studentRows);
        }
        return result("STUDENT_OVERVIEW", facts, departments);
    }

    private List<Map<String, Object>> studentsByDepartment(List<Student> allStudents) {
        return allStudents.stream()
                .sorted(Comparator.comparing(
                                (Student student) -> department(student.getDepartment()),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(
                                Student::getName,
                                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .limit(RESULT_LIMIT)
                .map(this::studentRow)
                .toList();
    }

    private QueryResult attendanceAnswer(String query) {
        List<Student> allStudents = students.findAll();
        List<Attendance> allRecords = attendance.findAll();
        Map<Long, AttendanceTotals> totals = new HashMap<>();

        for (Attendance record : allRecords) {
            if (record.getStudentId() == null) {
                continue;
            }
            AttendanceTotals studentTotals = totals.computeIfAbsent(
                    record.getStudentId(), ignored -> new AttendanceTotals());
            studentTotals.records++;
            if ("Present".equalsIgnoreCase(record.getStatus())) {
                studentTotals.present++;
            }
        }

        List<Map<String, Object>> studentRows = allStudents.stream()
                .map(student -> attendanceRow(student, totals.get(student.getId())))
                .toList();

        if (query.contains("month")) {
            Map<YearMonth, AttendanceTotals> monthlyTotals = new TreeMap<>();
            for (Attendance record : allRecords) {
                if (record.getAttendanceDate() == null) {
                    continue;
                }
                AttendanceTotals monthTotals = monthlyTotals.computeIfAbsent(
                        YearMonth.from(record.getAttendanceDate()),
                        ignored -> new AttendanceTotals());
                monthTotals.records++;
                if ("Present".equalsIgnoreCase(record.getStatus())) {
                    monthTotals.present++;
                }
            }
            List<Map<String, Object>> rows = monthlyTotals.entrySet().stream()
                    .map(entry -> row(
                            "month", entry.getKey().toString(),
                            "presentRecords", entry.getValue().present,
                            "totalRecords", entry.getValue().records,
                            "attendancePercentage", percentage(
                                    entry.getValue().present, entry.getValue().records)
                    ))
                    .toList();
            return result("MONTHLY_ATTENDANCE_SUMMARY", Map.of(
                    "calculation", "Present records divided by all recorded attendance rows",
                    "monthlyAttendance", rows
            ), rows);
        }

        if (query.contains("department")) {
            Map<String, AttendanceTotals> byDepartment = new TreeMap<>();
            Map<Long, String> studentDepartments = allStudents.stream()
                    .collect(Collectors.toMap(
                            Student::getId,
                            student -> department(student.getDepartment()),
                            (first, ignored) -> first
                    ));
            allStudents.forEach(student -> byDepartment.computeIfAbsent(
                    department(student.getDepartment()), ignored -> new AttendanceTotals()));
            for (Attendance record : allRecords) {
                String department = studentDepartments.get(record.getStudentId());
                if (department == null) {
                    continue;
                }
                AttendanceTotals departmentTotals = byDepartment.computeIfAbsent(
                        department, ignored -> new AttendanceTotals());
                departmentTotals.records++;
                if ("Present".equalsIgnoreCase(record.getStatus())) {
                    departmentTotals.present++;
                }
            }
            List<Map<String, Object>> rows = byDepartment.entrySet().stream()
                    .map(entry -> row(
                            "department", entry.getKey(),
                            "presentRecords", entry.getValue().present,
                            "totalRecords", entry.getValue().records,
                            "attendancePercentage", percentage(
                                    entry.getValue().present, entry.getValue().records)
                    ))
                    .toList();
            return result("DEPARTMENT_ATTENDANCE_SUMMARY", Map.of(
                    "calculation", "Present records divided by all recorded attendance rows in each department",
                    "departmentAttendance", rows
            ), rows);
        }

        List<Map<String, Object>> selected;
        String type;
        if (containsAny(query, "between", "75% and 80%", "75 and 80")) {
            selected = studentRows.stream()
                    .filter(item -> number(item.get("attendancePercentage")) >= 75
                            && number(item.get("attendancePercentage")) <= 80)
                    .toList();
            type = "ATTENDANCE_RANGE";
        } else if (containsAny(query, "lowest", "bottom")) {
            selected = studentRows.stream()
                    .sorted(Comparator.comparingDouble(
                            item -> number(item.get("attendancePercentage"))))
                    .limit(10)
                    .toList();
            type = "LOWEST_ATTENDANCE";
        } else if (containsAny(query, "summary", "overview", "report", "average")) {
            long present = allRecords.stream()
                    .filter(record -> "Present".equalsIgnoreCase(record.getStatus()))
                    .count();
            List<Map<String, Object>> atRisk = studentRows.stream()
                    .filter(item -> number(item.get("attendancePercentage")) < 75)
                    .sorted(Comparator.comparingDouble(
                            item -> number(item.get("attendancePercentage"))))
                    .limit(10)
                    .toList();
            Map<String, Object> facts = row(
                    "students", allStudents.size(),
                    "attendanceRecords", allRecords.size(),
                    "presentRecords", present,
                    "overallAttendancePercentage", percentage(present, allRecords.size()),
                    "studentsBelow75Percent", studentRows.stream()
                            .filter(item -> number(item.get("attendancePercentage")) < 75)
                            .count(),
                    "lowestAttendanceStudents", atRisk
            );
            return result("ATTENDANCE_SUMMARY", facts, atRisk);
        } else {
            selected = studentRows.stream()
                    .filter(item -> number(item.get("attendancePercentage")) < 75)
                    .sorted(Comparator.comparingDouble(
                            item -> number(item.get("attendancePercentage"))))
                    .toList();
            type = "ATTENDANCE_BELOW_THRESHOLD";
        }

        return result(type, row(
                "thresholdOrRange", type.equals("ATTENDANCE_RANGE")
                        ? "75% through 80%, inclusive"
                        : type.equals("LOWEST_ATTENDANCE")
                        ? "Lowest 10 students"
                        : "Below 75%",
                "matchCount", selected.size(),
                "calculation", "Present records divided by all recorded attendance rows; no records is 0%",
                "students", limitRows(selected)
        ), limitRows(selected));
    }

    private QueryResult academicAnswer(String query) {
        List<Student> allStudents = students.findAll();
        List<Mark> allMarks = marks.findAll();
        Map<Long, ScoreTotals> studentScores = new HashMap<>();
        Map<Long, Student> studentById = allStudents.stream()
                .filter(student -> student.getId() != null)
                .collect(Collectors.toMap(Student::getId, student -> student, (first, ignored) -> first));

        for (Mark mark : allMarks) {
            if (mark.getStudentId() == null || mark.getMarksObtained() == null
                    || mark.getMaxMarks() == null || mark.getMaxMarks() <= 0) {
                continue;
            }
            ScoreTotals totals = studentScores.computeIfAbsent(
                    mark.getStudentId(), ignored -> new ScoreTotals());
            totals.obtained += mark.getMarksObtained();
            totals.maximum += mark.getMaxMarks();
            totals.count++;
        }

        List<Map<String, Object>> studentRows = studentScores.entrySet().stream()
                .map(entry -> academicRow(studentById.get(entry.getKey()), entry.getValue()))
                .filter(row -> row != null)
                .toList();

        if (containsAny(query, "top", "highest", "best")) {
            List<Map<String, Object>> rows = studentRows.stream()
                    .sorted(Comparator.comparingDouble(
                                    (Map<String, Object> item) -> number(item.get("averagePercentage")))
                            .reversed())
                    .limit(10)
                    .toList();
            return result("TOP_PERFORMING_STUDENTS", Map.of(
                    "ranking", "Total marks obtained divided by total maximum marks per student",
                    "topStudents", rows
            ), rows);
        }

        if (containsAny(query, "below", "under", "support", "40%")) {
            List<Map<String, Object>> rows = studentRows.stream()
                    .filter(item -> number(item.get("averagePercentage")) < 40)
                    .sorted(Comparator.comparingDouble(
                            item -> number(item.get("averagePercentage"))))
                    .toList();
            return result("ACADEMIC_SUPPORT", Map.of(
                    "threshold", "Below 40% average across valid mark records",
                    "matchCount", rows.size(),
                    "students", limitRows(rows)
            ), limitRows(rows));
        }

        if (query.contains("department")) {
            Map<String, ScoreTotals> byDepartment = new TreeMap<>();
            for (Mark mark : allMarks) {
                Student student = studentById.get(mark.getStudentId());
                if (student == null || mark.getMarksObtained() == null
                        || mark.getMaxMarks() == null || mark.getMaxMarks() <= 0) {
                    continue;
                }
                ScoreTotals totals = byDepartment.computeIfAbsent(
                        department(student.getDepartment()), ignored -> new ScoreTotals());
                totals.obtained += mark.getMarksObtained();
                totals.maximum += mark.getMaxMarks();
                totals.count++;
            }
            List<Map<String, Object>> rows = byDepartment.entrySet().stream()
                    .map(entry -> row(
                            "department", entry.getKey(),
                            "markRecords", entry.getValue().count,
                            "averagePercentage", percentage(
                                    entry.getValue().obtained, entry.getValue().maximum)
                    ))
                    .toList();
            return result("DEPARTMENT_ACADEMIC_SUMMARY", Map.of(
                    "calculation", "Total marks obtained divided by total maximum marks per department",
                    "departments", rows
            ), rows);
        }

        double obtained = studentScores.values().stream().mapToDouble(item -> item.obtained).sum();
        double maximum = studentScores.values().stream().mapToDouble(item -> item.maximum).sum();
        Map<String, Object> facts = row(
                "studentsWithMarks", studentScores.size(),
                "validMarkRecords", studentScores.values().stream().mapToLong(item -> item.count).sum(),
                "overallAveragePercentage", percentage(obtained, maximum),
                "calculation", "Total marks obtained divided by total maximum marks"
        );
        return result("ACADEMIC_SUMMARY", facts, studentRows.stream()
                .sorted(Comparator.comparingDouble(
                        (Map<String, Object> item) -> number(item.get("averagePercentage")))
                        .reversed())
                .limit(10)
                .toList());
    }

    private QueryResult feeAnswer(String query) {
        List<Student> allStudents = students.findAll();
        List<Fee> allFees = fees.findAll();
        Map<Long, Student> studentById = allStudents.stream()
                .filter(student -> student.getId() != null)
                .collect(Collectors.toMap(Student::getId, student -> student, (first, ignored) -> first));
        LocalDate today = LocalDate.now();

        if (containsAny(query, "upcoming", "due date", "due soon")) {
            List<Map<String, Object>> rows = allFees.stream()
                    .filter(fee -> fee.getStudentId() != null && fee.getDueDate() != null
                            && !fee.getDueDate().isBefore(today)
                            && !fee.getDueDate().isAfter(today.plusDays(30))
                            && balance(fee) > 0)
                    .sorted(Comparator.comparing(Fee::getDueDate))
                    .limit(RESULT_LIMIT)
                    .map(fee -> feeRow(fee, studentById.get(fee.getStudentId())))
                    .toList();
            return result("UPCOMING_FEE_DUES", Map.of(
                    "window", "Due from today through the next 30 days, inclusive",
                    "dueCount", allFees.stream()
                            .filter(fee -> fee.getDueDate() != null
                                    && !fee.getDueDate().isBefore(today)
                                    && !fee.getDueDate().isAfter(today.plusDays(30))
                                    && balance(fee) > 0)
                            .count(),
                    "fees", rows
            ), rows);
        }

        double billed = allFees.stream().mapToDouble(fee -> amount(fee.getAmount())).sum();
        double collected = allFees.stream().mapToDouble(fee -> amount(fee.getPaidAmount())).sum();
        double pending = allFees.stream().mapToDouble(this::balance).sum();
        if (containsAny(query, "pending", "unpaid", "outstanding", "student")) {
            Map<Long, Double> studentBalances = new HashMap<>();
            for (Fee fee : allFees) {
                if (fee.getStudentId() != null && balance(fee) > 0) {
                    studentBalances.merge(fee.getStudentId(), balance(fee), Double::sum);
                }
            }
            List<Map<String, Object>> rows = studentBalances.entrySet().stream()
                    .map(entry -> feeStudentRow(
                            studentById.get(entry.getKey()), entry.getValue()))
                    .sorted(Comparator.comparingDouble(
                            (Map<String, Object> item) -> number(item.get("pendingAmount")))
                            .reversed())
                    .toList();
            return result("PENDING_FEES", Map.of(
                    "totalPendingFees", pending,
                    "studentsWithPendingFees", rows.size(),
                    "students", limitRows(rows)
            ), limitRows(rows));
        }

        return result("FEE_COLLECTION_SUMMARY", row(
                "totalFeesBilled", billed,
                "totalFeesCollected", collected,
                "totalPendingFees", pending,
                "feeRecords", allFees.size()
        ), List.of(row(
                "totalFeesBilled", billed,
                "totalFeesCollected", collected,
                "totalPendingFees", pending
        )));
    }

    private QueryResult announcementSummary() {
        List<Map<String, Object>> rows = notices.findAll().stream()
                .sorted(Comparator.comparing(
                        Notice::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .limit(10)
                .map(notice -> row(
                        "title", notice.getTitle(),
                        "message", notice.getMessage(),
                        "createdAt", notice.getCreatedAt()
                ))
                .toList();
        return result("LATEST_ANNOUNCEMENTS", Map.of(
                "announcementCount", notices.count(),
                "latestAnnouncements", rows
        ), rows);
    }

    private Map<String, Object> attendanceRow(Student student, AttendanceTotals totals) {
        long present = totals == null ? 0 : totals.present;
        long records = totals == null ? 0 : totals.records;
        return row(
                "studentId", student.getId(),
                "name", student.getName(),
                "department", department(student.getDepartment()),
                "presentRecords", present,
                "totalRecords", records,
                "attendancePercentage", percentage(present, records)
        );
    }

    private Map<String, Object> academicRow(Student student, ScoreTotals totals) {
        if (student == null) {
            return null;
        }
        return row(
                "studentId", student.getId(),
                "name", student.getName(),
                "department", department(student.getDepartment()),
                "markRecords", totals.count,
                "marksObtained", totals.obtained,
                "maximumMarks", totals.maximum,
                "averagePercentage", percentage(totals.obtained, totals.maximum)
        );
    }

    private Map<String, Object> feeRow(Fee fee, Student student) {
        return row(
                "studentId", fee.getStudentId(),
                "studentName", student == null ? "Unknown student" : student.getName(),
                "description", fee.getDescription(),
                "pendingAmount", balance(fee),
                "dueDate", fee.getDueDate()
        );
    }

    private Map<String, Object> feeStudentRow(Student student, double balance) {
        return row(
                "studentId", student == null ? null : student.getId(),
                "name", student == null ? "Unknown student" : student.getName(),
                "department", student == null ? "Unspecified" : department(student.getDepartment()),
                "pendingAmount", balance
        );
    }

    private Map<String, Object> studentRow(Student student) {
        return studentRow(student, false);
    }

    private Map<String, Object> studentRow(Student student, boolean includeEmail) {
        Map<String, Object> values = row(
                "studentId", student.getId(),
                "name", student.getName(),
                "department", department(student.getDepartment()),
                "yearOfStudy", student.getYearOfStudy(),
                "status", student.getStatus()
        );
        if (includeEmail) {
            values.put("email", student.getEmail());
        }
        return values;
    }

    private Map<String, Object> withoutEmail(Map<String, Object> studentRow) {
        Map<String, Object> sanitized = new LinkedHashMap<>(studentRow);
        sanitized.remove("email");
        return sanitized;
    }

    private List<Map<String, Object>> limitRows(List<Map<String, Object>> rows) {
        return rows.stream().limit(RESULT_LIMIT).toList();
    }

    private QueryResult result(
            String type,
            Map<String, Object> facts,
            List<Map<String, Object>> data) {
        try {
            Map<String, Object> context = row(
                    "queryType", type,
                    "verifiedFacts", redactPersonalFields(facts)
            );
            return new QueryResult(type, objectMapper.writeValueAsString(context), data);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize verified chatbot context", exception);
        }
    }

    private Object redactPersonalFields(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sanitized = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                String field = String.valueOf(key).toLowerCase(Locale.ROOT);
                if (!Set.of("studentid", "email", "phone")
                        .contains(field)) {
                    sanitized.put(String.valueOf(key), redactPersonalFields(item));
                }
            });
            return sanitized;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(this::redactPersonalFields).toList();
        }
        return value;
    }

    private List<String> searchTerms(String query) {
        Set<String> ignored = Set.of(
                "find", "search", "for", "the", "all", "student", "students",
                "record", "records", "by", "name", "email", "department", "or",
                "in", "on", "with", "show", "me", "whose", "is", "are", "a",
                "an", "and", "of", "to", "please", "containing", "called", "named"
        );
        return List.of(query.split("[^\\p{L}\\p{N}@._+-]+")).stream()
                .filter(term -> term.length() > 1 && !ignored.contains(term))
                .toList();
    }

    private boolean matches(Student student, List<String> terms) {
        String searchable = String.join(" ",
                student.getName() == null ? "" : student.getName(),
                student.getEmail() == null ? "" : student.getEmail(),
                student.getDepartment() == null ? "" : student.getDepartment()
        ).toLowerCase(Locale.ROOT);
        return terms.stream().allMatch(searchable::contains);
    }

    private String department(String value) {
        return value == null || value.isBlank() ? "Unspecified" : value;
    }

    private double percentage(double numerator, double denominator) {
        return denominator <= 0 ? 0 : numerator / denominator * 100.0;
    }

    private double balance(Fee fee) {
        return Math.max(0, amount(fee.getAmount()) - amount(fee.getPaidAmount()));
    }

    private double amount(Double value) {
        return value == null ? 0 : value;
    }

    private double number(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0;
    }

    private boolean containsAny(String value, String... fragments) {
        for (String fragment : fragments) {
            if (value.contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> row(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }

    record QueryResult(
            String type,
            String verifiedContext,
            List<Map<String, Object>> data) {
    }

    private static class AttendanceTotals {
        private long present;
        private long records;
    }

    private static class ScoreTotals {
        private double obtained;
        private double maximum;
        private long count;
    }
}
