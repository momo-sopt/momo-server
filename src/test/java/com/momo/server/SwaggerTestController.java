package com.momo.server;

import com.momo.server.domain.member.entity.Member;
import com.momo.server.domain.member.exception.InvalidNicknameException;
import com.momo.server.global.annotation.ApiExceptions;
import com.momo.server.global.code.GlobalErrorCode;
import com.momo.server.global.exception.BusinessException;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@TestComponent
@RestController
class SwaggerTestController implements SwaggerTestApi {
    @Override
    @GetMapping("/test/nickname")
    public String checkNickname(@RequestParam("nickname") String nickname) {
        return new Member(1L, nickname, 1).getNickname();
    }

    @Override
    @GetMapping("/test/pages")
    public String readPages() {
        throw new InvalidPageException();
    }

    @Override
    @GetMapping("/test/explicit")
    public String readExplicit() {
        throw new InvalidPageSizeException();
    }
}

interface SwaggerTestApi {
    @ApiExceptions(InvalidNicknameException.class)
    String checkNickname(String nickname);

    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(responseCode = "500", description = "서버 오류", content = @Content(
            mediaType = "application/json", examples = @ExampleObject(value = """
                    {"message":"기존 예시"}
                    """)))
    @ApiExceptions({InvalidPageException.class, InvalidPageSizeException.class, ServerException.class})
    String readPages();

    @ApiResponse(responseCode = "400", content = @Content(mediaType = "application/json",
            examples = @ExampleObject(name = "INVALID_PAGE", value = """
                    {"message":"직접 작성한 예시"}
                    """)))
    @ApiExceptions({InvalidPageException.class, InvalidPageSizeException.class})
    String readExplicit();

    class InvalidPageException extends BusinessException {
        public InvalidPageException() {
            super(GlobalErrorCode.INVALID_PAGE);
        }
    }

    class InvalidPageSizeException extends BusinessException {
        public InvalidPageSizeException() {
            super(GlobalErrorCode.INVALID_PAGE_SIZE);
        }
    }

    class ServerException extends BusinessException {
        public ServerException() {
            super(GlobalErrorCode.INTERNAL_SERVER_ERROR);
        }
    }
}
