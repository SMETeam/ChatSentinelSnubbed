package dev._2lstudios.chatsentinel.shared.modules;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev._2lstudios.chatsentinel.shared.chat.ChatEventResult;
import dev._2lstudios.chatsentinel.shared.chat.ChatPlayer;
import dev._2lstudios.chatsentinel.shared.utils.PatternUtil;

public class BlacklistModerationModule extends ModerationModule {
	private ModuleManager moduleManager;

	private boolean fakeMessage;
  	private boolean blockRawMessage;
	private Pattern pattern;

	private boolean censorshipEnabled;
	private String censorshipReplacement;

	public BlacklistModerationModule(ModuleManager moduleManager) {
		this.moduleManager = moduleManager;
	}

	public void loadData(boolean enabled, boolean fakeMessage, boolean censorshipEnabled, String censorshipReplacement, int maxWarns,
        String warnNotification, String[] commands, String[] patterns, boolean blockRawMessage) {
		setEnabled(enabled);
		setMaxWarns(maxWarns);
		setWarnNotification(warnNotification);
		setCommands(commands);
		this.fakeMessage = fakeMessage;
		this.censorshipEnabled = censorshipEnabled;
		this.censorshipReplacement = censorshipReplacement;
		this.pattern = PatternUtil.compile(patterns);
		this.blockRawMessage = blockRawMessage;
	}

	public boolean isFakeMessage() {
		return this.fakeMessage;
	}

	public boolean isCensorshipEnabled() {
		return censorshipEnabled;
	}

	public String getCensorshipReplacement() {
		return censorshipReplacement;
	}

	public boolean isBlockRawMessage() {
		return this.blockRawMessage;
	}

	public Pattern getPattern() {
		return pattern;
	}

	@Override
	public ChatEventResult processEvent(ChatPlayer chatPlayer, MessagesModule messagesModule, String playerName,
			String message, String lang) {
		if (!isEnabled()) {
			return null;
		}

		boolean cancelled = false;
		boolean hide = false;

		GeneralModule generalModule = moduleManager.getGeneralModule();
		WhitelistModule whitelistModule = moduleManager.getWhitelistModule();

		String sanitizedMessage = message;

		// Remove the command part
		if (sanitizedMessage.startsWith("/") && sanitizedMessage.contains(" ")) {
			sanitizedMessage = sanitizedMessage.substring(sanitizedMessage.indexOf(" "));
		}

		// Sanitize the remaining message without restoring the protected text jajaja
		if (generalModule.isSanitizeEnabled()) {
			sanitizedMessage = generalModule.sanitize(sanitizedMessage);
		}

		List<MatchRange> detected = findUnprotectedMatches(sanitizedMessage, generalModule, whitelistModule);
		if (!detected.isEmpty()) {
			LinkedHashSet<String> matches = new LinkedHashSet<>();
			for (MatchRange match : detected) {
				matches.add(match.text);
			}

			String matchedWord = String.join(", ", matches); // Join all matched words so like SWEAR, SWEAR etc hopefully
			if (isFakeMessage()) {
				hide = true;
			} else if (isCensorshipEnabled()) {
				String censoredMessage = censorUnprotected(message, generalModule, whitelistModule);
				if (censoredMessage.equals(message)) {
					cancelled = true;
				} else {
					message = censoredMessage;
				}
			} else if (isBlockRawMessage()) {
				cancelled = true;
			}

			ChatEventResult result = new ChatEventResult(message, cancelled, hide);
			result.setMatchedWord(matchedWord);
			return result;
		}

		return null;
	}

	private List<MatchRange> findUnprotectedMatches(String message, GeneralModule generalModule,
			WhitelistModule whitelistModule) {
		boolean[] protectedCharacters = new boolean[message.length()];
		if (generalModule.isSanitizeNames()) {
			markMatches(protectedCharacters, message, generalModule.getNicknamesPattern());
		}
		if (whitelistModule.isEnabled()) {
			markMatches(protectedCharacters, message, whitelistModule.getPattern());
		}

		List<MatchRange> matches = new ArrayList<>();
		Matcher matcher = pattern.matcher(message).useAnchoringBounds(false).useTransparentBounds(true);
		for (int start = 0; start < message.length();) {
			if (protectedCharacters[start]) {
				start++;
				continue;
			}
			int end = start + 1;
			while (end < message.length() && !protectedCharacters[end]) {
				end++;
			}
			matcher.region(start, end);
			while (matcher.find()) {
				if (matcher.end() > matcher.start()) {
					matches.add(new MatchRange(matcher.start(), matcher.end(), matcher.group()));
				}
			}
			start = end;
		}
		return matches;
	}

	private static void markMatches(boolean[] protectedCharacters, String message, Pattern protectedPattern) {
		Matcher matcher = protectedPattern.matcher(message);
		while (matcher.find()) {
			for (int i = matcher.start(); i < matcher.end(); i++) {
				protectedCharacters[i] = true;
			}
		}
	}

	private String censorUnprotected(String message, GeneralModule generalModule, WhitelistModule whitelistModule) {
		StringBuilder censored = new StringBuilder();
		int previousEnd = 0;
		for (MatchRange match : findUnprotectedMatches(message, generalModule, whitelistModule)) {
			censored.append(message, previousEnd, match.start);
			censored.append(censorshipReplacement);
			previousEnd = match.end;
		}
		censored.append(message, previousEnd, message.length());
		return censored.toString();
	}

	private static final class MatchRange {
		private final int start;
		private final int end;
		private final String text;

		private MatchRange(int start, int end, String text) {
			this.start = start;
			this.end = end;
			this.text = text;
		}
	}

	@Override
	public String getName() {
		return "Blacklist";
	}
}
