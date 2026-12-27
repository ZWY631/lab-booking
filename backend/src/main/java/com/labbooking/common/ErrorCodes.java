package com.labbooking.common;

public final class ErrorCodes {
    private ErrorCodes() {}
    public static final int OK = 0;
    public static final int BAD_REQUEST = 40000;
    public static final int UNAUTHORIZED = 40100;
    public static final int TOKEN_INVALID = 40101;
    public static final int ACCOUNT_DISABLED = 40102;
    public static final int LOGIN_FAILED = 40103;
    public static final int FORBIDDEN = 40300;
    public static final int FORBIDDEN_OTHER = 40301;
    public static final int NOT_FOUND = 40400;
    public static final int STATE_CHANGED = 40900;
    public static final int SERVER_ERROR = 50000;
    public static final int OLD_PASSWORD_WRONG = 41001;
    public static final int PASSWORD_INVALID = 41002;
    public static final int USERNAME_EXISTS = 41003;
    public static final int USER_NO_EXISTS = 41004;
    public static final int CANNOT_DISABLE_SELF = 41005;
    public static final int EQUIPMENT_CODE_EXISTS = 42001;
    public static final int EQUIPMENT_HAS_HISTORY = 42002;
    public static final int EQUIPMENT_UNAVAILABLE = 42003;
    public static final int RESV_START_PAST = 43001;
    public static final int RESV_TOO_FAR = 43002;
    public static final int RESV_TIME_RULE = 43003;
    public static final int RESV_CONFLICT = 43004;
    public static final int RESV_STATUS = 43005;
    public static final int RESV_CANCEL_LATE = 43006;
    public static final int REASON_REQUIRED = 43007;
    public static final int AUDIT_OVERDUE = 43008;
    public static final int AUDIT_CONFLICT = 43009;
    public static final int USAGE_TOO_EARLY = 44001;
    public static final int USAGE_TOO_LATE = 44002;
    public static final int NO_SHOW_TOO_EARLY = 44003;
    public static final int USAGE_DUPLICATE = 44004;
    public static final int USAGE_END_INVALID = 44005;
    public static final int USAGE_START_INVALID = 44006;
    public static final int CONSUMABLE_CODE_EXISTS = 45001;
    public static final int CONSUMABLE_HAS_TXN = 45002;
    public static final int CONSUMABLE_DISABLED = 45003;
    public static final int STOCK_INSUFFICIENT = 45004;
    public static final int TXN_ALREADY_REVERSED = 45005;
    public static final int TXN_REVERSE_OF_REVERSE = 45006;
    public static final int REVERSE_NEGATIVE = 45007;
    public static final int RECEIVER_ROLE = 45008;
    public static final int STAT_DATE_RANGE = 46001;
}
