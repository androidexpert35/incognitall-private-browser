package com.tony.incognitall.domain.model

/** Kinds of HTML date and time inputs a page can ask the user to fill in. */
enum class DateTimePromptType {

    /** Year, month, and day (`<input type="date">`). */
    DATE,

    /** Year and month (`<input type="month">`). */
    MONTH,

    /** ISO year and week (`<input type="week">`). */
    WEEK,

    /** Hour and minute (`<input type="time">`). */
    TIME,

    /** Date and time without a time zone (`<input type="datetime-local">`). */
    DATE_TIME,
}
