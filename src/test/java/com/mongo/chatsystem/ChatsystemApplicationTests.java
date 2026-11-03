package com.mongo.chatsystem;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.mongodb.uri=mongodb://localhost:27017/chatsystem_test",
        "spring.data.mongodb.uri=mongodb://localhost:27017/chatsystem_test",
        "mongock.enabled=false",
        "jwt.signer-key=1234567890123456789012345678901234567890123456789012345678901234"
})
class ChatsystemApplicationTests {

	@Test
	void contextLoads() {
	}

}
