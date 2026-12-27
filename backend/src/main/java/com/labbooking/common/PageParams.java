package com.labbooking.common;

import org.springframework.http.HttpStatus;

public final class PageParams {
    private PageParams() {}

    public static int page(Integer page) {
        int p = page == null ? 1 : page;
        if (p < 1) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "page 从 1 开始");
        }
        return p;
    }

    public static int size(Integer size) {
        int s = size == null ? 10 : size;
        if (s < 1 || s > 100) {
            throw new BizException(HttpStatus.BAD_REQUEST, ErrorCodes.BAD_REQUEST, "size 须在 1～100 之间");
        }
        return s;
    }

    public static int offset(int page, int size) {
        return (page - 1) * size;
    }
}
