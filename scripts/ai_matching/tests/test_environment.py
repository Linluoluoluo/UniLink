from __future__ import annotations

import unittest

from unilink_matching.environment import CandidateGroupEnvironment, Entity, EntityKind, GroupStatus


class EnvironmentTest(unittest.TestCase):
    def setUp(self) -> None:
        self.environment = CandidateGroupEnvironment(max_posts_per_group=2, repeat_show_cooldown=2)
        for entity in (
            Entity("intent-1", "user-1", "school-1", EntityKind.INTENT),
            Entity("post-1", "user-2", "school-1", EntityKind.POST, ("user-1",)),
            Entity("post-2", "user-3", "school-1", EntityKind.POST),
            Entity("post-3", "user-4", "school-1", EntityKind.POST),
            Entity("post-other-school", "user-5", "school-2", EntityKind.POST),
        ):
            self.environment.register_entity(entity)

    def test_user_count_is_deduplicated_and_post_limit_is_enforced(self) -> None:
        group, _ = self.environment.create_group("intent-1")
        group, _ = self.environment.edit_group(group.group_id, "ADD", "post-1", expected_version=1)
        group, _ = self.environment.edit_group(group.group_id, "ADD", "post-2", expected_version=2)
        self.assertEqual(self.environment.group_user_ids(group.group_id), {"user-1", "user-2", "user-3"})
        self.assertFalse(self.environment.can_add(group.group_id, "post-3"))
        with self.assertRaises(ValueError):
            self.environment.edit_group(group.group_id, "ADD", "post-3", expected_version=3)

    def test_cross_school_and_stale_version_are_rejected(self) -> None:
        group, _ = self.environment.create_group("intent-1")
        self.assertFalse(self.environment.can_add(group.group_id, "post-other-school"))
        with self.assertRaisesRegex(ValueError, "version conflict"):
            self.environment.edit_group(group.group_id, "ADD", "post-1", expected_version=99)

    def test_details_are_available_before_selection_and_repeat_show_is_masked(self) -> None:
        group, _ = self.environment.create_group("intent-1")
        group, _ = self.environment.edit_group(group.group_id, "ADD", "post-1", expected_version=1)
        details, _ = self.environment.show_group(group.group_id, "user-1", expected_version=2)
        self.assertEqual(details["entityIds"], ("intent-1", "post-1"))
        self.assertFalse(self.environment.can_show(group.group_id, "user-1"))
        self.environment.wait(5)
        self.environment.wait(5)
        self.assertTrue(self.environment.can_show(group.group_id, "user-1"))

    def test_post_merge_requires_every_owner_and_creates_new_activity(self) -> None:
        group, _ = self.environment.create_group("post-1")
        group, _ = self.environment.edit_group(group.group_id, "ADD", "post-2", expected_version=1)
        group = self.environment.propose_post_merge(group.group_id, expected_version=2)
        self.environment.record_merge_consent(group.group_id, "post-1", "user-2", True)
        with self.assertRaisesRegex(ValueError, "all post owners"):
            self.environment.finalize_post_merge(group.group_id, expected_version=4)
        self.environment.record_merge_consent(group.group_id, "post-2", "user-3", True)
        activity, reward = self.environment.finalize_post_merge(group.group_id, expected_version=5)
        self.assertEqual(activity.source_post_ids, ("post-1", "post-2"))
        self.assertEqual(self.environment.groups[group.group_id].status, GroupStatus.CONVERTED)
        self.assertGreater(reward, 0)

    def test_formal_commit_removes_user_entities_from_other_groups(self) -> None:
        first, _ = self.environment.create_group("intent-1")
        second, _ = self.environment.create_group("post-1")
        self.environment.edit_group(second.group_id, "ADD", "intent-1", expected_version=1)
        self.environment.commit_user("user-1")
        self.assertEqual(self.environment.groups[first.group_id].status, GroupStatus.EXPIRED)
        self.assertNotIn("intent-1", self.environment.groups[second.group_id].entity_ids)


if __name__ == "__main__":
    unittest.main()

