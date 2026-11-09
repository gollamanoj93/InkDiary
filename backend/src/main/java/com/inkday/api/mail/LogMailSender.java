package com.inkday.api.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Development: writes emails to the log instead of sending them, so links can be copied from there. */
class LogMailSender implements MailSender {

	private static final Logger log = LoggerFactory.getLogger(LogMailSender.class);

	@Override
	public void send(String to, String subject, String plainText) {
		log.info("Email (not sent, inkday.mail.type=log) to {}: {}\n{}", to, subject, plainText);
	}

}
