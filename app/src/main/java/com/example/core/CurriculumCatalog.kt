package com.example.core

/**
 * Authentic Nepal CDC Class 5–10 curriculum structure used for organizing
 * PDFs, Notes, Practice Questions, and AI resource search.
 */
object CurriculumCatalog {
    const val SUPER_ADMIN_EMAIL = "lamichhanechiteej@gmail.com"
    const val SUPER_ADMIN_DISPLAY_NAME = "Chiteej"
    const val PAYMENT_RECIPIENT_NAME = "Krishna Kumari Dahal"
    const val PAYMENT_RECIPIENT_PHONE = "9705649863"
    const val WEEKLY_PRICE_NPR = 20
    const val WEEKLY_DURATION_DAYS = 7
    const val MONTHLY_PRICE_NPR = 50
    const val MONTHLY_DURATION_DAYS = 30
    const val FREE_DAILY_AI_LIMIT = 10
    const val PAID_DAILY_AI_LIMIT = 50
    const val MAX_PDF_BYTES = 50L * 1024L * 1024L // 50 MB

    val classes: List<Int> = listOf(5, 6, 7, 8, 9, 10)

    fun subjectsForClass(classLevel: Int): List<String> = when (classLevel) {
        5, 6, 7 -> listOf(
            "English",
            "Nepali",
            "Mathematics",
            "Science",
            "Social Studies",
            "Computer",
            "Health & PE",
        )
        8 -> listOf(
            "English",
            "Nepali",
            "Mathematics",
            "Science",
            "Social Studies",
            "Computer",
            "Moral Education",
        )
        9, 10 -> listOf(
            "English",
            "Nepali",
            "Mathematics",
            "Science",
            "Social Studies",
            "Computer",
            "Accountancy",
            "Optional Mathematics",
        )
        else -> listOf("English", "Nepali", "Mathematics", "Science", "Social Studies", "Computer")
    }

    fun suggestedChapters(subject: String): List<String> = when (subject) {
        "Mathematics" -> listOf("Sets", "Arithmetic", "Algebra", "Geometry", "Trigonometry", "Statistics")
        "Science" -> listOf("Force & Motion", "Heat & Energy", "Electricity & Magnetism", "Matter & Elements", "Human Body", "Environment")
        "English" -> listOf("Reading Comprehension", "Grammar & Usage", "Essay Writing", "Letters & Notice", "Literature")
        "Nepali" -> listOf("पठन बोध", "व्याकरण", "निबन्ध लेखन", "कविता विश्लेषण", "कथा")
        "Social Studies" -> listOf("We & Our Society", "Nepal History", "Civic Awareness", "Geography", "Economics")
        "Computer" -> listOf("Fundamentals", "Number System", "Database", "QBASIC / Programming", "Networking & Web")
        "Accountancy" -> listOf("Journal Entries", "Ledger", "Trial Balance", "Final Accounts", "Office Procedures")
        "Optional Mathematics" -> listOf("Functions", "Polynomials", "Matrices", "Coordinate Geometry", "Vectors", "Trigonometry")
        else -> listOf("Chapter 1", "Chapter 2", "Chapter 3", "Chapter 4", "Revision")
    }
}
