package com.unilink.server.controller.buddy;

import com.unilink.server.common.BizException;
import com.unilink.server.common.R;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes={BuddyController.class,PunctualityController.class,BuddyAdminController.class})
public class BuddyExceptionAdvice {
    @ExceptionHandler(BizException.class)
    public ResponseEntity<R<Void>> business(BizException error) {
        return ResponseEntity.status(error.getCode()/100==403 ? 403 : 200)
                .body(R.fail(error.getCode(),error.getMessage()));
    }
}
