package com.inkday.api.common;

/**
 * The record does not exist or belongs to someone else. Both cases answer 404 so the API never
 * confirms that another user's record exists.
 */
public class NotFoundException extends RuntimeException {

	public NotFoundException(String what) {
		super(what + " not found");
	}

}
